# Démonstration — 9 scénarios

Swagger : http://localhost:8084/swagger-ui.html  
Préalable : `hotel_resilient_app` **healthy**. Les UUID des chambres **ne sont pas stables** (générés par Postgres). Les récupérer d’abord.

## 0. Préparer

1. **Chambres** → `GET /api/chambres` → Try it out → Execute.  
   Noter les `id` de `101` (SIMPLE, qty 5), `204` (DOUBLE, qty 3), `301` (SUITE, qty 1).  
   Ci-dessous : `{id101}`, `{id301}`, `{reservationId}`.
2. **Journal** → `DELETE /api/admin/erreurs` → **204**. Journal vide pour le scénario 8.

Garder le scénario 8 en avant-dernier : le journal accumule tout ce qui précède.

---

## 1. Cas normal — réserver, confirmer, annuler

**MS3 doit tourner** (`payment-service` sur `soa-network`).

**Réserver** — Réservations → `POST /api/reservations`

```json
{
  "chambreId": "{id101}",
  "nomClient": "Alice Martin",
  "quantite": 1,
  "dateArrivee": "2026-12-10",
  "dateDepart": "2026-12-13"
}
```

Attendu : **201**, `statut: EN_ATTENTE`, `paiementId: null`. Copier `id` → `{reservationId}`.

**Confirmer** — `PATCH /api/reservations/{reservationId}/confirmation` (pas de corps).

Attendu : **200**, `statut: CONFIRMEE`, `paiementId` renseigné.

**Annuler** — `PATCH /api/reservations/{reservationId}/annulation`.

Attendu : **200**, `statut: ANNULEE` (MS3 rembourse).

Sans MS3, la confirmation saute au scénario 6 (503) — le noter et continuer.

---

## 2. Erreurs métier

**Chambre inexistante** — `GET /api/chambres/00000000-0000-0000-0000-000000000001`  
→ **404** `{ timestamp, status: 404, error: "Not Found", message: "Ressource introuvable", path: "/api/chambres/…" }`

**Plus de chambres** — `POST /api/reservations` (suite `301`, quantité 1 en stock) :

```json
{
  "chambreId": "{id301}",
  "nomClient": "Trop Gourmand",
  "quantite": 2,
  "dateArrivee": "2026-12-10",
  "dateDepart": "2026-12-13"
}
```

→ **409** `"Chambres insuffisantes"`

**Confirmer une réservation annulée**

1. `POST /api/reservations` (qty 1 sur `{id101}`, nom `Annulee Demo`).
2. `PATCH …/annulation` → **200** `ANNULEE`.
3. `PATCH …/confirmation` → **409** `"Opération impossible dans ce statut"`

**Dates invalides** — `POST /api/reservations` :

```json
{
  "chambreId": "{id101}",
  "nomClient": "Dates Inversees",
  "quantite": 1,
  "dateArrivee": "2026-12-20",
  "dateDepart": "2026-12-10"
}
```

→ **400** message contenant `"Dates invalides"`.

---

## 3. Bugs (couche HTTP)

**UUID mal formé** — `GET /api/chambres/abc` → **400** `"Identifiant invalide"`

**JSON cassé** — Swagger envoie du JSON valide. Dans un autre onglet / curl :

```bash
curl -s -X POST http://localhost:8084/api/chambres -H "Content-Type: application/json" -d "{"
```

→ **400** `"Corps de requête illisible"`

**Mauvais verbe** :

```bash
curl -s -X DELETE http://localhost:8084/api/chambres
```

→ **405** `"Méthode non autorisée"`

**Accept non supporté (406)** — dans Swagger, `GET /api/chambres`, dropdown de réponse : si PDF n’est pas proposé, curl :

```bash
curl -s -H "Accept: application/pdf" http://localhost:8084/api/chambres
```

→ **406** `"Format de réponse non supporté"` (corps JSON forcé).

**Content-Type non supporté (415)** :

```bash
curl -s -X POST http://localhost:8084/api/chambres -H "Content-Type: text/plain" -d "pas du json"
```

→ **415** `"Format de requête non supporté"`

JSON **et** XML : `GET /api/chambres` avec `Accept: application/xml` → 200 XML. À montrer en une phrase.

---

## 4. Paiement refusé

**MS3 doit tourner.** La spec MS3 prévoit un paramètre de test qui force le refus. Le nom n’est pas encore calé (on suppose `forcerRefus=true` côté MS3). Tant qu’il n’est pas branché dans `PaiementClient`, deux façons de le montrer :

1. Activer le refus forcé **dans Swagger MS3**, puis `PATCH …/confirmation` depuis MS4.
2. Dès que le nom est fixé : l’ajouter en query sur `POST /api/paiements` et le relayer depuis MS4.

Attendu côté MS4 : **409** `"Paiement refusé, réservation non confirmée"`, `GET` de la réservation toujours `EN_ATTENTE`, `paiementId` null.

---

## 5. Pannes aléatoires

**Simulation** → `PUT /api/admin/simulation`

```json
{
  "pannesAleatoires": true,
  "lenteur": false,
  "indisponible": false
}
```

Puis **10 fois** `GET /api/chambres` (Execute × 10). Mélange de **200** et de **503** au format commun. Swagger UI continue de charger (exclu de `/api/**`).

Remettre à zéro **avant** le scénario suivant :

```json
{
  "pannesAleatoires": false,
  "lenteur": false,
  "indisponible": false
}
```

---

## 6. Payment Service arrêté

```bash
docker stop payment-service
```

(Si MS3 n’était déjà pas lancé, c’est le cas par défaut de `docker compose up` de MS4 seul.)

`POST /api/reservations` (qty 1, `{id101}`, nom `Sans Paiement`) puis `PATCH …/confirmation`.

Attendu : **503** `"Service temporairement indisponible"` après les 3 reprises Resilience4j.  
`GET` de la réservation : toujours `EN_ATTENTE`.

Observer le coupe-circuit en direct :
- `GET http://localhost:8084/actuator/circuitbreakers` (instance `paiement` : `CLOSED` → `OPEN` après 5 appels en échec, puis `HALF_OPEN` après 10 s)
- `GET http://localhost:8084/actuator/circuitbreakerevents` (historique des transitions)

Relancer MS3 si besoin pour plus tard : `docker start payment-service`.

---

## 7. Lenteur de MS3 → 504

**Dépend de l’interrupteur de lenteur chez le Membre 3** (option retenue en Phase 7). Notre `readTimeout` est **2 s** ; le sleep MS3 doit le dépasser.

Attendu : `PATCH …/confirmation` → **504** `"Délai dépassé"`, réservation `EN_ATTENTE`.

Fallback démo si MS3 n’a pas l’interrupteur : pointer `PAIEMENT_BASE_URL` vers une adresse qui accepte la connexion sans répondre, ou bouchon `@Profile("demo")` — non codé ici.

---

## 8. Journal

**Journal** → `GET /api/admin/erreurs` (`size=100`). Optionnel : `codeHttp=503`.

Attendu : les 4xx/5xx des scénarios 2, 3, 5, 6 (et 4/7 si joués) sont listés : `codeHttp`, `message` (`GET /api/chambres — …`), `dateErreur`. C’est la couche d’observabilité.

---

## 9. Redémarrage automatique

**Ce n’est pas** `indisponible=true` (le healthcheck est hors simulation ; Compose **ignore** le statut `unhealthy`), et **ce n’est pas** `docker kill` (toute commande d’arrêt venant de la CLI Docker pose un indicateur d’arrêt manuel que `unless-stopped` et `always` respectent volontairement).

Pour simuler un crash vu par le démon comme non initié par l’utilisateur, envoyer le signal **depuis l’intérieur** du conteneur vers le PID 1 :

```bash
docker exec hotel_resilient_app kill 1
docker inspect -f '{{.RestartCount}}' hotel_resilient_app   # doit passer à 1
docker compose ps                                           # le conteneur est remonté
```

Attendu : le démon n’a rien initié, aucun indicateur d’arrêt manuel n’est posé, la politique `restart: unless-stopped` s’applique aussitôt (`RestartCount = 1`) et le conteneur redevient `healthy` (~15–20 s, dans le `start_period` de 40 s).

Swagger : http://localhost:8084/swagger-ui.html. L’état de simulation (mémoire) est **perdu** — les trois interrupteurs sont à `false`.
