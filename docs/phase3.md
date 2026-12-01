# Phase 3 — Métier chambres

## Endpoints observés (`/api/chambres`)

Swagger : tag **Chambres**, 5 opérations, UI sur `http://localhost:8084/swagger-ui.html`.

| Méthode | URI | Comportement observé |
|---|---|---|
| `POST` | `/api/chambres` | **201** + `Location: http://localhost:8084/api/chambres/{uuid}`. Corps : `{ id, numeroChambre, typeChambre, prixNuit, quantite }` — **pas de `version`**. Ex. chambre `SWG9` → id `b54da058-…`. |
| `GET` | `/api/chambres?typeChambre=DOUBLE&page=0&size=5` | **200** `PageResponse` : `content` (ex. seed `204` + créées), `page=0`, `size=5`, `totalElements`, `totalPages`. Filtre SQL : `where type_chambre = ?`. |
| `GET` | `/api/chambres/{id}` | **200** la chambre ; UUID inconnu → **404** (`Ressource introuvable`). |
| `PUT` | `/api/chambres/{id}` | **200**, prix/quantité mis à jour (test : 70 → 75, qty 2 → 3). |
| `DELETE` | `/api/chambres/{id}` | **204** si aucune réservation `EN_ATTENTE`/`CONFIRMEE` ; **409** `{ status: 409, error: Conflict, message: "Chambre encore réservée" }` sinon. |

`mvnw test` : **BUILD SUCCESS** (dont `ChambreApiTest`).

## Pourquoi `Specification`

Deux filtres optionnels (`typeChambre`, `prixMax`) feraient 4 méthodes dérivées ; `Specification` compose des prédicats **null-safe** et le même patron servira aux 3 filtres des réservations.

## Vérification « réservation active »

Le seed n’a **pas** de réservation. Test `ChambreApiTest` :

1. `POST` une SUITE, `INSERT` JDBC `reservations_hotel` en `EN_ATTENTE`.
2. `DELETE` → **409** et le message `"Chambre encore réservée"` (pas de trace PostgreSQL).
3. SQL Hibernate : `existsByChambreIdAndStatutIn` (`statut in (?,?)`) **avant** le `delete`.

Une chambre sans réservation se supprime en **204**.

## Suite (Phase 4, pas commencée)

Réservations : CRUD + `peutAllerVers`, décrément de stock, verrou **`@Version` → 409 « réessayez »**, mapping DTO **dans le service** (relation `LAZY`).
