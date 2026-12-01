# Phase 5 — Exceptions globales et journal

## Tableau des 11 handlers

| Exception | Code | Message client |
|---|---|---|
| `RessourceIntrouvableException` | 404 | Ressource introuvable |
| `ConflitMetierException` | 409 | message métier (stock, statut…) |
| `ObjectOptimisticLockingFailureException` | 409 | Donnée modifiée entre-temps, réessayez |
| `MethodArgumentNotValidException` | 400 | Données invalides (`champ: motif; …`) |
| `MethodArgumentTypeMismatchException` | 400 | Identifiant invalide |
| `HttpMessageNotReadableException` | 400 | Corps de requête illisible |
| `HttpRequestMethodNotSupportedException` | 405 | Méthode non autorisée |
| `HttpMediaTypeNotAcceptableException` | 406 | Format de réponse non supporté |
| `HttpMediaTypeNotSupportedException` | 415 | Format de requête non supporté |
| `ServiceIndisponibleException` | 503 / 504 | message porté (503 ou 504) |
| `Exception` | 500 | Erreur interne (stack dans les logs SLF4J) |

Format commun : `{ timestamp, status, error, message, path }`.  
Journal : `METHOD /uri — message` (tronqué à 1000). Pas d’héritage de `ResponseEntityExceptionHandler`.

## `REQUIRES_NEW`

Le rollback métier **effacerait** l’insert du journal s’il partageait la même transaction. `REQUIRES_NEW` commit à part.

Indispensable en **Phase 6** : remboursement échoué **pendant** une transaction encore ouverte — la réservation reste `ANNULEE`, l’échec est quand même journalisé (§5.3).

`try/catch` autour du save : si PostgreSQL est down, on log fichier, on **ne masque pas** l’erreur client.

## Handler 406

Le client a demandé un type qu’on ne produit pas : Spring ne peut plus négocier le corps. On force `Content-Type: application/json` sur la `ResponseEntity`.

## Test journal

`GestionErreursTest` : `DELETE` journal → 11 erreurs du tableau → `GET /api/admin/erreurs` **`totalElements = 11`** → `DELETE` → 0.  
`mvnw test` : **9 tests, BUILD SUCCESS**.

## Étape 7 (404 URI inconnue)

**Abandonnée.** `spring.web.resources.add-mappings: false` casse Swagger UI (ressources statiques). Hors spec.

## Suite (Phase 6, pas commencée)

`RestClient` vers MS3, timeouts sur le client (D4), Resilience4j retry + circuit breaker, `ConfirmationService` découpé T1 → HTTP → T2.
