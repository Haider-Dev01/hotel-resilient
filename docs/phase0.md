# Phase 0 — Fondations et configuration

## Fichiers créés

| Fichier | Rôle |
|---|---|
| `pom.xml` | Dépendances : web, JPA, PostgreSQL, validation, Resilience4j, AOP, Springdoc, XML, Actuator, Flyway |
| `src/main/resources/application.yml` | Port 8084, datasource 5433, `ddl-auto: validate`, Flyway, pagination max 100, URL paiement, Actuator, Swagger |
| `config/WebConfig.java` | Force JSON par défaut (sinon le navigateur reçoit du XML) |
| `config/OpenApiConfig.java` | Titre / description / version de Swagger |
| `erreur/package-info.java` | Squelette du package d’exceptions (Phase 5) |
| `chambre/`, `chambre/dto/` | Squelette métier chambres (Phase 1+) |
| `reservation/`, `reservation/dto/` | Squelette métier réservations (Phase 1+) |
| `paiement/`, `paiement/dto/` | Squelette client Payment Service (Phase 6) |
| `simulation/`, `simulation/dto/` | Squelette pannes simulées (Phase 7) |
| `journal/` | Squelette journal d’erreurs (Phase 5) |
| `db/migration/V1__schema.sql` | 3 tables, contraintes CHECK/UNIQUE/FK, index |
| `db/migration/V2__seed.sql` | 3 chambres de départ (`ON CONFLICT DO NOTHING`) |

## Vérifications

| Contrôle | Résultat | Comment revérifier |
|---|---|---|
| Compilation | `mvnw compile` → **BUILD SUCCESS** | `.\mvnw.cmd -DskipTests compile` |
| Démarrage | Flyway **v1 + v2** appliquées, Hibernate **validate** OK, `Started HotelResilientApplication` | `.\mvnw.cmd -DskipTests spring-boot:run` |
| Health | `GET /actuator/health` → `200` `{"status":"UP"}` | navigateur ou `curl http://localhost:8084/actuator/health` |
| Swagger | `/swagger-ui.html` redirige (302) vers `/swagger-ui/index.html` (**200**, UI vide) | `http://localhost:8084/swagger-ui.html` |
| Tables | `chambres`, `reservations_hotel`, `journal_erreurs` + contraintes + seed 101/204/301 | `docker exec hotel_resilient_db psql -U admin -d hotel_resilient_db -c "\dt"` puis `\d chambres` |

Prérequis : `docker compose up -d` (PostgreSQL sur **5433**).

## Problèmes possibles

| Symptôme | Cause | Solution |
|---|---|---|
| `Unsupported Database` | Flyway 10 sans driver PG | garder `flyway-database-postgresql` |
| Réponses XML dans le navigateur | `jackson-dataformat-xml` + `Accept` HTML/XML | `WebConfig` : `defaultContentType(JSON)` |
| Hibernate veut créer les tables | `ddl-auto: update` | rester en `validate` : seul Flyway touche au schéma |
| Port 5433 refusé | conteneur arrêté | `docker compose up -d` |
| `/actuator/env` visible | `include: '*'` | n’exposer que `health,info` |

## À retenir pour le jury

Cette phase ne fait **pas** le métier : elle pose le cadre.

1. **Flyway commande le schéma**, Hibernate le **contrôle** (`validate`). Les `CHECK` SQL (type de chambre, dates, stock) n’existent pas si on laisse Hibernate créer les tables.
2. Packages **par feature** (`chambre/`, `reservation/`, …) = un dossier = un sujet, plus simple à expliquer qu’une découpe controller/service/repository.
3. **JSON par défaut** malgré le support XML : le contrat de la spec (JSON **et** XML) ne doit pas casser Swagger ni le navigateur.
4. L’URL du paiement est une **propriété** (`paiement.base-url`), pas une constante : local `8083`, Docker un autre host.
5. Actuator est volontairement **minimal** : santé du service, pas les secrets de config.

Phrase type : *« Au démarrage, Flyway applique le schéma versionné ; Hibernate vérifie que le code JPA correspond ; Swagger et `/actuator/health` prouvent que le squelette tourne avant d’écrire le métier. »*
