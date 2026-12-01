# Hotel Service résilient (MS4)

Microservice de réservation d’hôtel (port **8084**) : chambres, réservations, paiement via MS3, journal d’erreurs, simulation de pannes.

## Prérequis

- Docker Desktop
- Réseau partagé avec les autres microservices (créé **une fois** pour les 4 membres) :

```bash
docker network create soa-network
```

Si le réseau existe déjà : `Error: network with name soa-network already exists` — c’est normal, on continue.

## Lancer

```bash
docker compose up --build
```

Attendre que `hotel_resilient_app` passe **healthy** (`docker ps`). Premier build : Maven télécharge les dépendances (plusieurs minutes). Le port **8084** doit être libre (arrêter un `spring-boot:run` local s’il tourne encore).

| | |
|---|---|
| Swagger | http://localhost:8084/swagger-ui.html |
| Santé | http://localhost:8084/actuator/health |
| Base | `localhost:5433` · `hotel_resilient_db` · `admin` / `password123` |

Démonstration pas à pas : [`docs/demo.md`](docs/demo.md). Traçabilité spec : [`docs/conformite.md`](docs/conformite.md).

Le Payment Service (MS3) n’est **pas** requis au démarrage. Sans lui, tout fonctionne sauf la confirmation (`PATCH …/confirmation` → 503). Pour les scénarios 1, 4 et 7, MS3 doit être sur `soa-network` sous le nom d’hôte `payment-service` (port 8083).

## Relancer à zéro

```bash
docker compose down -v
docker compose up --build
```

`-v` supprime le volume Postgres : Flyway réapplique le schéma et le seed (`101`, `204`, `301`).
