# Phase 2 — Contrat d'API

## DTO et règles de validation

| DTO | Rôle | Validation |
|---|---|---|
| `ChambreRequest` | Entrée création / modification chambre | `@NotBlank` numéro ; `@NotNull` type (enum) ; `@Positive` prix ; `@PositiveOrZero` quantité |
| `ChambreResponse` | Sortie chambre | Pas de `version` (ne fuit pas au client) |
| `ReservationRequest` | Création réservation | `chambreId` `@NotNull` ; nom `@NotBlank @Size(max=200)` ; quantité `@Positive` ; arrivée `@FutureOrPresent` ; départ après arrivée |
| `ReservationUpdateRequest` | PATCH dates / quantité | Même règles dates et quantité ; pas de `chambreId` ni `nomClient` |
| `ReservationResponse` | Sortie réservation | `paiementId` et `avertissement` nullable (Phases 5–6) |
| `commun.dto.PageResponse<T>` | Listes paginées | 5 champs spec : `content, page, size, totalElements, totalPages` |
| `erreur.ErreurResponse` | Format d’erreur commun | DTO seul ; handler en Phase 5 |

XML : `@JacksonXmlRootElement` sur les réponses ; `@JacksonXmlElementWrapper(localName = "content")` sur la liste de page.

Swagger : `@Schema` sur les classes et les champs métier (prix, dates, nom, version absente).

## Validation croisée des dates

Implémentée par **`@AssertTrue` sur `isPeriodeValide()`** du record (`dateDepart.isAfter(dateArrivee)`).

Une annotation **de champ** (`@Future` sur `dateDepart`) ne suffit pas : elle ne compare pas deux propriétés. Si l’arrivée est nulle, la méthode retourne `true` pour laisser `@NotNull` parler.

Message aligné spec : `"Dates invalides"`.

## `PageResponse` vs `Page<T>` Spring

`Page<T>` sérialise `pageable` / `sort` et n’est plus le contrat d’API ; **`PageResponse`** expose exactement les 5 champs de la spec.

## Tests

`ContratApiValidationTest` (Bean Validation, sans contrôleur) :

- `dateDepart` avant `dateArrivee` → violation `"Dates invalides"`
- `prixNuit = 0` → violation sur `prixNuit`

`mvnw compile` et `mvnw test` : **BUILD SUCCESS** (3 tests, 0 échec).

## Suite (Phase 3, pas commencée)

Premier contrôleur réel : **chambres** (`ChambreService` + `ChambreController`, 5 URI, `Location` sur 201), mapping entité → DTO **dans le service**, pagination via `PageResponse`.
