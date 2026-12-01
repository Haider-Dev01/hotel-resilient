# Phase 1 — Modèle de données et persistance

## Fichiers créés

| Fichier | Rôle |
|---|---|
| `chambre/TypeChambre.java` | Enum `SIMPLE`, `DOUBLE`, `SUITE` (aligné sur `ck_chambre_type`) |
| `chambre/Chambre.java` | Entité `chambres` + `@Version` (pas de `@OneToMany`) |
| `chambre/ChambreRepository.java` | `JpaRepository<Chambre, UUID>` |
| `reservation/StatutReservation.java` | Enum + machine à états `peutAllerVers()` |
| `reservation/ReservationHotel.java` | Entité `reservations_hotel` + `@ManyToOne(LAZY)` |
| `reservation/ReservationRepository.java` | `JpaRepository<ReservationHotel, UUID>` |
| `journal/JournalErreur.java` | Entité `journal_erreurs` |
| `journal/JournalRepository.java` | `JpaRepository<JournalErreur, UUID>` |

Aucun DTO, aucun contrôleur.

## Mapping notable

### `Chambre`
- **`@Enumerated(STRING)`** sur `typeChambre` : le défaut JPA (`ORDINAL`) écrirait `0,1,2` et casserait `CHECK (type_chambre IN ('SIMPLE',…))`.
- **`@Version Integer`** : Hibernate ajoute `AND version = ?` au `UPDATE`. Deux clients sur la dernière chambre → un succès, un `ObjectOptimisticLockingFailureException` (futur 409). Jamais assigné à la main.
- **`BigDecimal` + `precision=10, scale=2`** : correspond à `NUMERIC(10,2)`. Un `double` fausse les montants.
- **`GenerationType.UUID`** : l’id est connu **avant** l’insert → futur en-tête `Location` du 201.
- **Pas de `@OneToMany`** : on n’embarque pas toutes les réservations d’une chambre (N+1).

### `ReservationHotel`
- **`@ManyToOne(LAZY)`** vers `Chambre` : il faut l’entité pour décrémenter `quantite` et faire bouger `@Version`. Un simple `UUID chambreId` forcerait une 2ᵉ requête.
- **`@Enumerated(STRING)`** + défaut `EN_ATTENTE` : même raison que le type de chambre, pour `ck_reservation_statut`.
- **`paiementId` UUID nullable, sans FK** : le paiement vit dans **une autre base** (MS3). Une relation JPA serait un mensonge.
- **`LocalDate`** pour les dates : type `DATE` SQL, pas un timestamp.

### `StatutReservation.peutAllerVers`
Toute la spec §5 tient dans cette méthode :
- `EN_ATTENTE` → `CONFIRMEE` ou `ANNULEE`
- `CONFIRMEE` → `ANNULEE`
- **même statut → `true`** (idempotence : `ANNULEE.peutAllerVers(ANNULEE) == true`)
- `ANNULEE` → `CONFIRMEE` / `EN_ATTENTE` → `false`

### `JournalErreur`
Colonnes alignées : `TIMESTAMP` → `LocalDateTime`, `message` `VARCHAR(1000)`.

## `ddl-auto: validate`

Démarrage **sans** `SchemaManagementException`. Hibernate 6.6 a accepté les 3 entités.

Extraits du log (`mvnw spring-boot:run`) :

```
Finished Spring Data repository scanning … Found 3 JPA repository interfaces.
Successfully validated 2 migrations
Schema "public" is up to date. No migration necessary.
Initialized JPA EntityManagerFactory for persistence unit 'default'
Started HotelResilientApplication in 13.614 seconds
```

Revérifier : `.\mvnw.cmd -DskipTests spring-boot:run` — si un champ JPA ne colle plus au DDL, Hibernate s’arrête **ici**, pas en production.

## Suite (Phase 2, pas commencée)

- DTO `record` (requête / réponse), **jamais** d’entité exposée
- Validation : `@NotBlank`, `@Positive`, `@FutureOrPresent`, règle **de classe** `date_depart > date_arrivee`
- `PageResponse<T>` maison (pas `Page` Spring)
- `ErreurResponse` au format spec
- JSON **et** XML (`@JacksonXmlRootElement`)
- Annotations Swagger sur les futurs contrôleurs
