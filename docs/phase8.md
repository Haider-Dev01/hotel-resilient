# Phase 8 — Docker, santé et démonstration

## Dockerfile

Multi-étapes. L’image finale ne contient ni Maven ni les sources.

| Étape | Image | Rôle |
|---|---|---|
| `build` | `maven:3.9-eclipse-temurin-17` | `mvn dependency:go-offline` **avant** `COPY src` : les deps sont une couche à part ; un changement de code ne relance pas le téléchargement. Puis `mvn clean package -DskipTests` |
| runtime | `eclipse-temurin:17-jre-alpine` | Copie le fat jar, `EXPOSE 8084`, `java -jar app.jar` |

`mvn` de l’image, **pas** `./mvnw` : le wrapper Windows a des CRLF (`/bin/sh^M: bad interpreter`).

`-DskipTests` : les tests ont besoin de Postgres, ils se lancent hors image (`.\mvnw test`).

`.dockerignore` : `target/`, `.git`, `docs/`, le PDF.

## docker-compose.yml

| Réglage | Rôle |
|---|---|
| `hotel-resilient-db` `postgres:16-alpine` | Base dédiée, port hôte **5433** → 5432 interne |
| `healthcheck` `pg_isready` | `depends_on: condition: service_healthy` : Flyway ne part pas trop tôt |
| volume `hotel_data` | Données persistées ; `docker compose down -v` pour repartir de zéro |
| `SPRING_DATASOURCE_URL=jdbc:postgresql://hotel-resilient-db:5432/…` | Nom de service + **5432** (pas 5433) |
| `PAIEMENT_BASE_URL=http://payment-service:8083` | Liaison relâchée → `paiement.base-url`, aucune conf supplémentaire |
| `wget -qO- http://localhost:8084/actuator/health` | Santé de l’app (busybox, pas `curl`) |
| `start_period: 40s` | Spring Boot met 15–30 s ; les échecs pendant cette fenêtre ne comptent pas |
| `restart: unless-stopped` | Relance si le **processus s’arrête**, pas si le healthcheck est `unhealthy` |
| `networks: [default, soa-network]` | `default` = Postgres ; `soa-network` (external) = MS3 |

Actuator n’expose que `health,info,circuitbreakers,circuitbreakerevents` — jamais `*`, pas `/actuator/env`.

## Les 4 pièges, évités

| Piège | Ce qui a été fait | Observé |
|---|---|---|
| Port de la base | JDBC du conteneur : `hotel-resilient-db:5432` | Flyway v1+v2, app `healthy` |
| `curl` absent de l’Alpine JRE | Healthcheck en `wget` | `wget -qO- /actuator/health` → `{"status":"UP"}` dans le conteneur |
| Pas de `start_period` | `start_period: 40s` | Premier `healthy` en ~24 s, jamais `unhealthy` au boot |
| Réseau partagé absent | `docker network create soa-network` puis `external: true` | App jointe à `hotel_resilient_default` **et** `soa-network` |

## Redémarrage automatique — formulation correcte

**`restart: unless-stopped` ne réagit pas au `healthcheck`.** Docker Engine et Compose relancent un conteneur qui **s’arrête** ; ils ignorent `unhealthy` (Swarm / Kubernetes seulement). Le healthcheck sert à `depends_on: service_healthy` et à la visibilité dans `docker compose ps`.

Par ailleurs, `docker kill` (comme `docker stop`) vient de la CLI Docker : le démon pose un **indicateur d’arrêt manuel**, que `unless-stopped` et `always` respectent délibérément — ce n’est pas un défaut de Docker Desktop, c’est le comportement documenté.

Le scénario 9 se démontre donc en tuant le PID 1 **de l’intérieur** du conteneur :

```bash
docker exec hotel_resilient_app kill 1
docker inspect -f '{{.RestartCount}}' hotel_resilient_app   # passe à 1
docker compose ps                                           # remonte seul puis redevient healthy
```

Le démon n’ayant rien initié, aucun drapeau d’arrêt manuel n’est posé et la politique `restart: unless-stopped` relance immédiatement le conteneur.

## MS4 démarre sans MS3

`soa-network` créé, **aucun** `payment-service` attaché.

| Contrôle | Résultat |
|---|---|
| `docker compose up --build` | Image construite, db `healthy`, app `healthy` |
| `GET /actuator/health` | `{"status":"UP"}` |
| `GET /api/chambres` | 200, seed `101` / `204` / `301` |
| Swagger | http://localhost:8084/swagger-ui.html — tags Simulation, Journal, Chambres, Réservations |
| `POST /api/reservations` | **201** `EN_ATTENTE` |
| `PATCH …/confirmation` | **503** `{status: 503, error: "Service Unavailable", message: "Service temporairement indisponible", path: "…/confirmation"}` après les 3 reprises |
| `GET` de la réservation | toujours `EN_ATTENTE`, `paiementId: null` |

Aucune dépendance dure au démarrage : c’est une propriété à montrer.

## Réseau partagé

`soa-network` existe (créé une fois). L’app y est attachée, alias `hotel-resilient-app` / `hotel_resilient_app`. **MS3 n’y est pas encore** : `UnknownHostException: payment-service` sur la confirmation, traduit en 503. Les 4 membres doivent utiliser **le même nom** de réseau et le hostname `payment-service` pour MS3.

## Bilan du projet

**Couvert** : schéma Flyway + UUID ; CRUD chambres/réservations + machine à états ; verrou `@Version` ; format d’erreur commun + journal `REQUIRES_NEW` ; paiement T1 → HTTP → T2, retry, circuit breaker, timeouts client, rapprochement 409 ; simulation Filter vs Interceptor ; Docker + santé + démo 9 scénarios.

**Ouvert**

| Sujet | Pourquoi | Parade démo |
|---|---|---|
| Lenteur MS3 (scénario 7 → 504) | La spec MS3 n’a pas d’interrupteur de lenteur | Option 1 : le Membre 3 ajoute un `sleep` > 2 s |
| Refus forcé (scénario 4) | Nom du paramètre MS3 non calé ; `PaiementClient` n’envoie que `{reservationId, montant}` | Activer le refus dans Swagger MS3, ou relayer le query param dès qu’il est nommé |
| Prix non figé | Montant = `prix_nuit` **courant** × nuits × qty à la confirmation | Accepté par la spec ; en prod on figerait le prix sur la réservation |
| Remboursement échoué | Réservation `ANNULEE` + journal + `avertissement` | Réconciliation manuelle |
