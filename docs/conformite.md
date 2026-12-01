# Conformité — checklist de la spec

Les points de la section « Checklist avant de présenter » du PDF. Document à ouvrir si le jury demande « où avez-vous traité tel point ? ».

| Exigence de la spec | Où c'est implémenté | Comment le prouver |
|---|---|---|
| Base de données propre au service, tables du document | `V1__schema.sql` : `chambres` (+ `version`), `reservations_hotel` (+ `paiement_id`), `journal_erreurs`. Base `hotel_resilient_db`, rien d’autre n’y accède | `docker exec hotel_resilient_db psql -U admin -d hotel_resilient_db -c "\dt"` puis `\d chambres` |
| Identifiants UUID partout | `@GeneratedValue(strategy = GenerationType.UUID)` sur les 3 entités ; path params `UUID` | `GET /api/chambres` : `id` au format UUID, jamais `1, 2, 3` |
| Toutes les URI du tableau, path et query params | `ChambreController` `/api/chambres` ; `ReservationController` `/api/reservations` (+ `…/confirmation`, `…/annulation`) ; `SimulationController` `/api/admin/simulation` ; `JournalController` `/api/admin/erreurs?codeHttp=&page=&size=` | Swagger : tags Chambres, Réservations, Simulation, Journal |
| CRUD complet et adapté au métier | Chambres : POST/GET/PUT/DELETE. Réservations : POST/GET/PUT/DELETE + PATCH d’état (confirmer, annuler). Pas de PUT d’état | Scénario 1 de `docs/demo.md` + `DELETE` seulement si `ANNULEE` |
| Pagination sur toutes les listes | `PageResponse<T>` (`content, page, size, totalElements, totalPages`) ; `max-page-size: 100` | `GET /api/chambres?page=0&size=2` ; `size=1000000` est borné à 100 |
| JSON et XML acceptés et renvoyés | `jackson-dataformat-xml` ; `WebConfig` force JSON par défaut (navigateur) ; pas de `produces=JSON` sur les contrôleurs | Swagger : dropdown `application/xml` sur `GET /api/chambres` ; `Accept: application/pdf` → 406 |
| Validation des données et bons codes HTTP | DTO `@NotNull/@NotBlank/@Positive/@FutureOrPresent/@AssertTrue` ; `GlobalExceptionHandler` (11 handlers) ; format `{timestamp, status, error, message, path}` | Scénarios 2 et 3 : 400, 404, 405, 406, 409, 415 |
| Swagger accessible et documenté | Springdoc, `OpenApiConfig`, `@Tag` / `@Operation` / `@ApiResponse` / `@Schema` | http://localhost:8084/swagger-ui.html — Try it out, pas Postman |
| Données de départ pour tester tout de suite | `V2__seed.sql` : chambres `101` SIMPLE, `204` DOUBLE, `301` SUITE (`ON CONFLICT DO NOTHING`) | `GET /api/chambres` juste après `docker compose up` |
| Redémarrage automatique (Docker) en cas de panne | `restart: unless-stopped` sur app et db ; healthcheck `/actuator/health` (visibilité + `depends_on`) | Scénario 9 : `docker exec hotel_resilient_app kill 1`, puis `RestartCount = 1` et `docker compose ps` — **pas** `docker kill` ni `indisponible` |
| Catalogue des erreurs (section 7) et cas limites (section 8) | Handlers 400–415, 404, 409, 500, 503, 504 ; `@Version` ; annulation idempotente ; `@Size(max=200)` ; `max-page-size` ; delete chambre réservée → 409 | `GestionErreursTest`, `ContratApiValidationTest`, `ReservationConcurrenceTest`, `StatutReservationTest`, scénarios 2–3 |
| Pannes simulées activables depuis Swagger | `EtatSimulation` (mémoire) + `SimulationInterceptor` + `PUT /api/admin/simulation` ; `/api/admin/**` exclu | Scénario 5 ; en `indisponible`, `GET /api/admin/simulation` reste 200 |
| Appel au Payment Service : timeout, retry, coupe-circuit, fallback | `RestClient` connect 1 s / read 2 s ; `@Retry` 3× ; `@CircuitBreaker` ; fallback → 503/504 ; observabilité `/actuator/circuitbreakers` | `ConfirmationPaiementTest` (7 cas) ; `GET /actuator/circuitbreakers` ; scénarios 1, 4, 6, 7 |
| Journal des erreurs consultable | `JournalService` `@Transactional(REQUIRES_NEW)` ; `GET`/`DELETE /api/admin/erreurs` | Scénario 8 : le journal contient les 4xx/5xx des scénarios précédents |
