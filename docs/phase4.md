# Phase 4 — Réservations, machine à états et concurrence

## Déroulement métier

**Réserver** — une transaction : charger la chambre → si `quantite < demande` 409 « Chambres insuffisantes » → `quantite -= demande` (entité dirty, `@Version`) → insert `EN_ATTENTE` → commit. Hibernate : `UPDATE chambres SET … version=? WHERE id=? AND version=?`. Les dates viennent du `@Valid` du DTO.

**Modifier** — seulement `EN_ATTENTE`. `delta = nouvelle − ancienne` ; si `delta > 0` et stock `< delta` → 409. `quantite -= delta` (un delta négatif **rend** des chambres). Pas de remise à zéro du stock.

**Annuler** — si déjà `ANNULEE` → 200, **aucune** libération. Sinon `peutAllerVers(ANNULEE)` → `quantite += réservation` → `ANNULEE`.

**Confirmer** (`ConfirmationService`, encore local) — `peutAllerVers(CONFIRMEE)` sinon 409 « Opération impossible dans ce statut » → `CONFIRMEE`. Le stock ne bouge pas (déjà retiré à la réservation). Phase 6 insérera T1 → HTTP paiement → T2 ici.

**Supprimer** — seulement `ANNULEE` (204). Le stock a déjà été rendu à l’annulation.

## Idempotence de l’annulation **avant** la libération

Si on libérait puis on passait à `ANNULEE`, un second `PATCH …/annulation` rendrait le stock **une deuxième fois**. Le test `statut == ANNULEE` en tête empêche ça : 200, stock inchangé (vérifié dans `ReservationMachineEtatsTest`).

## Verrou optimiste

Requête Hibernate observée :

```sql
update chambres set …, version=? where id=? and version=?
```

Le `AND version=?` est le verrou : 0 ligne affectée → `ObjectOptimisticLockingFailureException` **au commit / flush**, pas à `save()`. D’où le handler global (pas un `try/catch` autour du save). Traduction HTTP : **409** « Donnée modifiée entre-temps, réessayez ».

Si le 2ᵉ thread lit **après** le commit du 1ᵉʳ, il voit `quantite = 0` → `ConflitMetierException` « Chambres insuffisantes ». Les deux 409 sont valides.

## Test de concurrence (observé)

`ReservationConcurrenceTest` : chambre `quantite = 1`, 2 threads, `CountDownLatch`, **pas** de `@Transactional` de test.

Résultat de cette exécution :

- **1 succès** (thread2), **1 échec** (thread1)
- échec = `ObjectOptimisticLockingFailureException` (« Row was updated or deleted by another transaction »)
- deux `UPDATE … WHERE version=?` dans les logs
- `chambre.quantite == 0` à la fin, jamais négatif

`mvnw test` : **8 tests, BUILD SUCCESS**.

Machine à états HTTP : `EN_ATTENTE→CONFIRMEE` 200, re-confirmer 409, `CONFIRMEE→ANNULEE` 200, re-annuler 200, `ANNULEE→CONFIRMEE` 409, `EN_ATTENTE→ANNULEE` 200.

## Suite (Phase 5, pas commencée)

Les 8 handlers restants (400, 405, 406, 415, 500, UUID, etc.) + `JournalService` en `REQUIRES_NEW` pour que l’écriture survive au rollback.
