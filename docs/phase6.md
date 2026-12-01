# Phase 6 — Intégration résiliente du Payment Service

## T1 → HTTP → T2

```
T1  ConfirmationEtapes.preparer     COMMIT  (vérif EN_ATTENTE, montant)
HTTP PaiementClient.payer           hors transaction  (+ rapprochement si 409)
T2  ConfirmationEtapes.finaliser    COMMIT  (re-contrôle EN_ATTENTE, CONFIRMEE + paiementId)
```

L’HTTP est **hors** transaction : une `@Transactional` autour de l’appel retiendrait connexion et verrous 2–7 s ; sous charge le pool Hikari se vide.

`ConfirmationEtapes` est un **bean distinct** : `@Transactional` sur `this.preparer()` dans la même classe **contournerait le proxy** (auto-invocation) — T1/T2 n’ouvriraient aucune transaction.

## Tableau des pannes

| Cas MS3 | Réservation | Client |
|---|---|---|
| `201` + `ACCEPTE` | `CONFIRMEE` + `paiementId` | 200 |
| `201` + `REFUSE` | reste `EN_ATTENTE` | 409 Paiement refusé |
| `400` | `EN_ATTENTE` | 400 + message |
| `409` déjà payé | rapprochement GET → `CONFIRMEE` | 200 |
| `5xx` | retry ×3 puis `EN_ATTENTE` | 503 |
| Connexion refusée | idem | 503 |
| Timeout lecture (`SocketTimeoutException`) | idem | 504 |
| Circuit ouvert | **aucun HTTP** | 503 immédiat |
| Annulée entre T1 et T2 + paiement accepté | reste `ANNULEE`, remboursement | 200 |
| Remboursement en échec | `ANNULEE` quand même + journal + `avertissement` | 200 |

## Idempotence

MS3 n’accepte **qu’un** paiement `ACCEPTE` par `reservationId`. Cette clé existe déjà : un retry après timeout ne débite pas deux fois, il reçoit `409 « déjà payé »`. Ce 409 est un **succès** : le premier POST a abouti, on a perdu l’id. Le GET `/api/paiements?reservationId=&statut=ACCEPTE` le récupère (**test 3**).

Sans rapprochement : client débité, réservation `EN_ATTENTE` — le pire cas du projet.

## Resilience4j

- Timeouts **sur le client** (`connect` 1 s, `read` 2 s), **pas** de `@TimeLimiter`.
- `@Retry(fallbackMethod)` **à l’extérieur**, `@CircuitBreaker` **sans** fallback : ordre `Retry(CB(appel))`.
- `retry-exceptions` / `record-exceptions` en liste blanche (`ResourceAccessException`, `HttpServerErrorException`). Un `201 REFUSE` n’ouvre pas le circuit.
- `minimum-number-of-calls: 5` (défaut 100 = circuit mort en démo).
- Pire cas : `2 + 0,2 + 2 + 0,4 + 2` ≈ **6,6 s**. `max-attempts: 3` conservé.

## Tests (`ConfirmationPaiementTest`)

`mvnw test` : **17 tests, BUILD SUCCESS**, dont **7/7** paiement.

| # | Résultat |
|---|---|
| 1 | `201 ACCEPTE` → `CONFIRMEE`, `paiementId` posé |
| 2 | `201 REFUSE` → `EN_ATTENTE`, 409 |
| 3 | **`409` → GET rapprochement → `CONFIRMEE`** |
| 4 | connexion refusée ×3 → 503, `EN_ATTENTE` |
| 5 | `SocketTimeoutException` ×3 → 504 |
| 6 | circuit `OPEN` → 503, mock sans nouvel appel |
| 7 | remboursement 500 ×3 → `ANNULEE` + `avertissement` + 1 ligne journal |

Le mock est branché sur le `RestTemplate` dont la `requestFactory` alimente le `RestClient` (même factory que les timeouts 1 s / 2 s).

## Limites

- **Prix non figé** : montant = `prix_nuit` **courant** × nuits × quantité à la confirmation. La spec l’accepte ; en prod on figerait le prix sur la réservation.
- Remboursement échoué : cohérence à terme, réconciliation manuelle (journal).
- Java 17 : `instanceof Type t`, pas de `switch` pattern matching.

## Contrat Membre 3 (à caler)

- Paramètre de refus forcé : on suppose **`forcerRefus=true`** (non envoyé tant que le nom n’est pas tranché).
- **Pas de lenteur dans la spec MS3** alors que le scénario 7 en a besoin. En test on simule un `SocketTimeoutException`. En démo : soit MS3 ajoute un délai, soit on s’appuie sur notre `readTimeout` 2 s.

## Suite (Phase 7, pas commencée)

Simulation de pannes (`HandlerInterceptor`), exclusions `/api/admin/**`, `/actuator/health`, Swagger.
