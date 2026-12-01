# Plan de réalisation — Microservice 4 : Hotel Service Résilient

> Projet SOA · Spring Boot 3.4.4 · Java 17 · PostgreSQL 16 · port 8084 · `com.soa.hotel`
> Ce document est le plan de référence. Chaque phase est autonome et vérifiable avant de passer à la suivante.

---

## 1. Périmètre en une page

| | |
|---|---|
| **Ce que c'est** | Le microservice 2 (hôtel) + 5 couches de robustesse |
| **Métier** | Chambres et réservations de chambres (CRUD + machine à états) |
| **Dépendance externe** | Payment Service (MS3, port 8083) en HTTP |
| **Ce qui est propre à MS4** | `chambres.version`, `reservations_hotel.paiement_id`, table `journal_erreurs`, confirmation payante, annulation remboursée, simulation de pannes, Resilience4j |
| **Le point critique** | La confirmation est une **transaction distribuée** sur 2 bases qu'on ne peut pas mettre dans une seule transaction SQL |

### Les 5 couches de robustesse

| Couche | Problème qu'elle résout | Phase |
|---|---|---|
| Exceptions globales | Ne jamais renvoyer une erreur technique brute | 5 |
| Concurrence | Deux clients, une seule dernière chambre | 4 |
| Résilience réseau | Le paiement est lent, absent ou cassé | 6 |
| Simulation de pannes | Prouver les 3 précédentes en démo | 7 |
| Journal | Retrouver ce qui s'est passé | 5 |

---

## 2. Décisions d'architecture globales (à figer maintenant)

| # | Décision | Retenu | Alternative écartée | Pourquoi |
|---|---|---|---|---|
| D1 | Organisation des packages | **Par feature** (`chambre/`, `reservation/`, `paiement/`…) | Par couche (`controller/`, `service/`, `repository/`) | Un dossier = un sujet métier complet ; plus lisible pour un jury. La version par couche reste acceptable si ton enseignant l'impose |
| D2 | Schéma de base | **Flyway** (`V1__schema.sql`, `V2__seed.sql`) + `ddl-auto: validate` | `ddl-auto: update` | Hibernate ne crée **pas** les contraintes `CHECK`. Flyway donne le schéma exact validé + versionné |
| D3 | Client HTTP vers MS3 | **`RestClient`** (Spring 6.1) | `RestTemplate` (maintenance), `WebClient` (réactif inutile ici) | Synchrone, moderne, suffisant |
| D4 | Timeout du paiement | **Sur le client HTTP** (`connectTimeout` / `readTimeout`) | `@TimeLimiter` Resilience4j | `@TimeLimiter` exige un retour `CompletableFuture` : il est **ignoré** sur une méthode synchrone. Piège classique |
| D5 | Protection de la concurrence | **Verrou optimiste `@Version`** | `UPDATE … WHERE quantite >= ?` atomique | La spec exige un `409 « réessayez »`, que seul le verrou optimiste produit (§8.1) |
| D6 | Interception des pannes simulées | **`HandlerInterceptor`** | `Filter` servlet | Un `Filter` est **hors** du `DispatcherServlet` : son exception échappe au `@RestControllerAdvice` → format d'erreur cassé et aucune entrée au journal |
| D7 | Entités exposées au client | **Jamais** — DTO en entrée et en sortie | Renvoyer les entités JPA | `version` ne doit pas fuiter ; le client ne doit pas pouvoir fixer `id` ni `statut` |
| D8 | Pagination | **`PageResponse<T>` maison** | `Page<T>` de Spring | La spec impose exactement `content, page, size, totalElements, totalPages` ; `Page<T>` sérialise autre chose et émet un warning en Boot 3 |

---

## 3. Structure de dossiers et de fichiers

```
hotel_resilient/
├── pom.xml                                   # deps : web, data-jpa, postgresql, validation,
│                                             #        resilience4j-spring-boot3, aop, springdoc,
│                                             #        jackson-dataformat-xml, actuator, flyway
├── docker-compose.yml                        # service app + postgres + healthcheck + restart
├── Dockerfile                                # multi-stage : maven build → JRE 17 runtime
├── plan.md                                   # ce document
└── src/main/
    ├── resources/
    │   ├── application.yml                   # datasource, jpa, flyway, resilience4j, paiement.base-url
    │   └── db/migration/
    │       ├── V1__schema.sql                # 3 tables + 10 contraintes + 5 index (déjà validé)
    │       └── V2__seed.sql                  # 3 chambres de départ (ON CONFLICT DO NOTHING)
    └── java/com/soa/hotel/
        ├── HotelResilientApplication.java    # @SpringBootApplication
        │
        ├── config/
        │   ├── OpenApiConfig.java            # titre, description, tags Swagger
        │   ├── WebConfig.java                # defaultContentType=JSON, max-page-size, enregistre l'interceptor
        │   └── RestClientConfig.java         # RestClient + connectTimeout 1s / readTimeout 2s
        │
        ├── chambre/
        │   ├── Chambre.java                  # @Entity, @Version, enum TypeChambre en STRING
        │   ├── TypeChambre.java              # SIMPLE, DOUBLE, SUITE
        │   ├── ChambreRepository.java        # JpaRepository + JpaSpecificationExecutor
        │   ├── ChambreService.java           # règles métier + @Transactional
        │   ├── ChambreController.java        # 5 URI /api/chambres
        │   └── dto/
        │       ├── ChambreRequest.java       # record + @NotBlank @Positive
        │       └── ChambreResponse.java      # record (sans version)
        │
        ├── reservation/
        │   ├── ReservationHotel.java         # @Entity, @ManyToOne(LAZY) vers Chambre, paiementId
        │   ├── StatutReservation.java        # enum + peutAllerVers() ← machine à états explicite
        │   ├── ReservationRepository.java
        │   ├── ReservationService.java       # réserver, modifier, annuler  (métier local)
        │   ├── ConfirmationService.java      # confirmer + payer  ← orchestration distribuée
        │   ├── ReservationController.java    # 7 URI /api/reservations
        │   └── dto/
        │       ├── ReservationRequest.java   # + validation croisée des dates
        │       ├── ReservationUpdateRequest.java
        │       └── ReservationResponse.java  # + paiementId + avertissement (nullable)
        │
        ├── paiement/
        │   ├── PaiementClient.java           # @Retry @CircuitBreaker + fallback ← cœur résilience
        │   ├── CalculateurMontant.java       # quantite × nuits × prixNuit en BigDecimal
        │   └── dto/
        │       ├── PaiementRequest.java      # {reservationId, montant}
        │       ├── PaiementResponse.java     # {id, reservationId, montant, statut, datePaiement}
        │       └── ResultatPaiement.java     # sealed : Accepte | Refuse | Invalide | Indisponible | Timeout
        │
        ├── simulation/
        │   ├── EtatSimulation.java           # 3 AtomicBoolean (en mémoire, thread-safe)
        │   ├── SimulationInterceptor.java    # preHandle : exclut /api/admin, /actuator, /swagger
        │   ├── SimulationController.java     # GET + PUT /api/admin/simulation
        │   └── dto/SimulationRequest.java
        │
        ├── journal/
        │   ├── JournalErreur.java            # @Entity
        │   ├── JournalRepository.java
        │   ├── JournalService.java           # @Transactional(REQUIRES_NEW) ← survit au rollback
        │   └── JournalController.java        # GET + DELETE /api/admin/erreurs
        │
        └── erreur/
            ├── GlobalExceptionHandler.java   # @RestControllerAdvice : 11 handlers
            ├── ErreurResponse.java           # record : timestamp, status, error, message, path
            ├── RessourceIntrouvableException.java   # → 404
            ├── ConflitMetierException.java          # → 409
            └── ServiceIndisponibleException.java    # → 503 / 504
```

### Rôle de chaque classe, en une ligne

| Fichier | Contenu |
|---|---|
| `Chambre` | État d'un type de chambre + `@Version` qui bloque les écritures concurrentes |
| `StatutReservation` | Les 3 statuts **et** les transitions autorisées, au même endroit |
| `ReservationService` | Tout le métier qui ne sort pas du service (réserver, modifier, annuler local) |
| `ConfirmationService` | La seule classe qui orchestre 2 bases : découpe en T1 → HTTP → T2 |
| `PaiementClient` | Traduit HTTP et pannes en `ResultatPaiement`, jamais d'exception brute au-dessus |
| `CalculateurMontant` | Isolé pour être testable seul (nuits, arrondis, `BigDecimal`) |
| `EtatSimulation` | 3 interrupteurs en mémoire ; perdus au redémarrage, c'est voulu |
| `SimulationInterceptor` | Applique les pannes avant le contrôleur, en laissant passer admin et santé |
| `JournalService` | Écrit l'erreur dans sa **propre** transaction, sinon le rollback l'efface |
| `GlobalExceptionHandler` | Point unique : chaque exception → code HTTP + format commun + journal |

---

## 4. Les phases

---

### Phase 0 — Fondations et configuration

**Objectif** : le squelette démarre, Swagger répond, la base est migrée par Flyway.

| Étape | Contenu |
|---|---|
| 0.1 | Compléter `pom.xml` : resilience4j-spring-boot3 2.2.0, aop, springdoc 2.7.0, jackson-dataformat-xml, actuator, flyway-core + flyway-database-postgresql |
| 0.2 | `application.yml` : datasource (5433), `ddl-auto: validate`, flyway activé, `max-page-size: 100`, `paiement.base-url` |
| 0.3 | Créer les 9 packages vides + `HotelResilientApplication` + `OpenApiConfig` |
| 0.4 | `V1__schema.sql` (le DDL déjà validé) et `V2__seed.sql` |

**System design**

| Point | Décision | Pourquoi |
|---|---|---|
| `ddl-auto` | `validate` | Hibernate vérifie que les entités correspondent au schéma Flyway, sans jamais le modifier. Détecte les désalignements au démarrage, pas en production |
| URL du paiement | Propriété `paiement.base-url` + variable d'env | `localhost:8083` en local, `http://payment-service:8083` en Docker. Jamais en dur |

**Pièges**

- Flyway 10+ exige **deux** artefacts pour PostgreSQL : `flyway-core` **et** `flyway-database-postgresql`. Sans le second : `Unsupported Database`.
- `jackson-dataformat-xml` sur le classpath change la négociation de contenu : un navigateur envoie `Accept: text/html,…,application/xml;q=0.9` et reçoit du **XML** au lieu du JSON. Corriger dans `WebConfig` :
  `configurer.defaultContentType(MediaType.APPLICATION_JSON)`.
- Ne jamais mettre `produces = APPLICATION_JSON_VALUE` sur les contrôleurs : ça casse le support XML exigé par la spec.

**Critère de sortie** : `mvnw spring-boot:run` démarre, `/swagger-ui.html` s'affiche, `/actuator/health` renvoie `UP`, les 3 tables existent avec leurs 10 contraintes.

---

### Phase 1 — Modèle de données et persistance

**Objectif** : les 3 entités JPA correspondent exactement au schéma, `validate` passe.

| Étape | Contenu |
|---|---|
| 1.1 | `Chambre` + `TypeChambre` + `@Version` |
| 1.2 | `ReservationHotel` + `StatutReservation` + `@ManyToOne(LAZY)` |
| 1.3 | `JournalErreur` + les 3 repositories |

**System design**

| Choix | Retenu | Alternative | Analyse |
|---|---|---|---|
| Mapping des enums | `@Enumerated(EnumType.STRING)` | `ORDINAL` (le défaut JPA) | `ORDINAL` stocke `0,1,2` → viole le `CHECK (statut IN ('EN_ATTENTE',…))`. À déclarer **explicitement** |
| Lien réservation → chambre | `@ManyToOne(fetch = LAZY)` | Champ `UUID chambreId` brut | Il faut charger la `Chambre` pour décrémenter `quantite` et déclencher `@Version`. L'UUID brut obligerait à une requête séparée |
| Lien chambre → réservations | **Absent** (pas de `@OneToMany`) | Relation bidirectionnelle | Un `@OneToMany` chargerait toutes les réservations d'une chambre et ouvrirait la porte au N+1. On interroge le repository quand on en a besoin |
| Génération des UUID | `@GeneratedValue(strategy = UUID)` | `DEFAULT gen_random_uuid()` côté base | Avec JPA, l'id est connu **avant** l'insert → nécessaire pour l'en-tête `Location` du 201 |
| Montants | `BigDecimal` ↔ `NUMERIC(10,2)` | `double` | Les arrondis binaires faussent tout calcul financier |

**Pièges**

- `LazyInitializationException` si le mapping entité → DTO se fait dans le contrôleur. Règle : **le mapping se fait dans le service, dans la transaction** ; le contrôleur ne voit que des DTO.
- `@Version` doit être un type **objet** (`Integer`) et ne jamais être affecté à la main.

**Critère de sortie** : l'application démarre avec `ddl-auto: validate` sans erreur — c'est la preuve que les entités et le DDL sont alignés.

---

### Phase 2 — Contrat d'API

**Objectif** : figer les DTO, la validation, la pagination, le format d'erreur et les deux formats JSON/XML, **avant** d'écrire le métier.

| Étape | Contenu |
|---|---|
| 2.1 | DTO requêtes/réponses en `record` + annotations de validation |
| 2.2 | Validation croisée des dates (`date_depart > date_arrivee`, `date_arrivee` non passée) |
| 2.3 | `PageResponse<T>` + `ErreurResponse` |
| 2.4 | Annotations XML + `@Operation` / `@ApiResponse` Swagger |

**System design**

| Besoin | Solution | Note |
|---|---|---|
| Champs obligatoires | `@NotNull`, `@NotBlank`, `@Positive` | Déclenche `MethodArgumentNotValidException` → 400 |
| Date d'arrivée non passée | `@FutureOrPresent` | |
| Départ après arrivée | Validation **de classe** : méthode `@AssertTrue` sur le record, ou annotation personnalisée | Impossible avec une annotation de champ : la règle porte sur deux champs |
| Nom de 10 000 caractères (§8.8) | `@Size(max = 200)` aligné sur `VARCHAR(200)` | Sinon l'erreur remonte de PostgreSQL en 500 au lieu de 400 |
| `size=1000000` (§8.7) | `spring.data.web.pageable.max-page-size: 100` | Spring **borne silencieusement**, aucune erreur |

**Format d'erreur unique** (imposé par la spec) :
```json
{ "timestamp": "...", "status": 409, "error": "Conflict",
  "message": "Chambres insuffisantes", "path": "/api/reservations" }
```

**Pièges**

- En XML, une liste a besoin de `@JacksonXmlElementWrapper(localName = "content")` sinon les éléments sont aplatis.
- Les `record` Java fonctionnent avec Jackson XML, mais le nom de la balise racine vient de `@JacksonXmlRootElement`.

**Critère de sortie** : Swagger liste toutes les URI avec leurs schémas ; un POST invalide renvoie un 400 au bon format.

---

### Phase 3 — Métier : chambres

**Objectif** : première tranche verticale complète. Elle fixe le patron que suivront les autres.

| Étape | Contenu |
|---|---|
| 3.1 | `ChambreService` : créer, lister (filtré/paginé), consulter, modifier, supprimer |
| 3.2 | `ChambreController` : 5 URI + `Location` sur le 201 |

**System design — filtres optionnels**

| Solution | Requête | Verdict |
|---|---|---|
| Méthode dérivée par combinaison | `findByTypeChambreAndPrixNuitLessThanEqual(…)` | ❌ 4 méthodes pour 2 filtres optionnels, explose à chaque ajout |
| `@Query` avec gardes nulles | `WHERE (:type IS NULL OR type_chambre = :type) AND (:prixMax IS NULL OR prix_nuit <= :prixMax)` | ✅ Simple et lisible pour 2 filtres |
| `Specification` (Criteria API) | Prédicats composés dynamiquement | ✅ La bonne réponse dès 3 filtres (`/api/reservations` en a 3) |

→ **`Specification`** pour les deux ressources, par cohérence.

**Piège**

- Supprimer une chambre réservée doit donner **409 métier**, pas une erreur de clé étrangère brute. Le service vérifie d'abord :
  `existsByChambreIdAndStatutIn(EN_ATTENTE, CONFIRMEE)`. La FK reste le garde-fou de dernier recours.

**Critère de sortie** : les 5 URI chambres passent dans Swagger, filtres et pagination inclus.

---

### Phase 4 — Métier : réservations, machine à états et concurrence

**Objectif** : tout le métier local + la protection contre les accès simultanés (§8.1).

| Étape | Contenu |
|---|---|
| 4.1 | `StatutReservation.peutAllerVers()` — la machine à états en un seul endroit |
| 4.2 | Réserver : vérifier le stock, décrémenter, créer en `EN_ATTENTE` — une transaction |
| 4.3 | Annuler (idempotent) et modifier (recalcul du delta de quantité) |
| 4.4 | Verrou optimiste → `409 « réessayez »` |

**Concepts de base**

| Terme | Définition courte |
|---|---|
| **Transaction** | Groupe d'opérations SQL validées ensemble (`COMMIT`) ou annulées ensemble (`ROLLBACK`) |
| **Atomicité** | Tout ou rien : impossible d'avoir la réservation créée sans la quantité décrémentée (§5.5) |
| **Lost update** | Deux transactions lisent `quantite = 1`, calculent `1 - 1 = 0` et écrivent `0`. Deux réservations pour une seule chambre |
| **Verrou optimiste** | On ne verrouille rien ; on vérifie au moment d'écrire que la ligne n'a pas changé (via `version`) |
| **Verrou pessimiste** | On verrouille la ligne dès la lecture (`SELECT … FOR UPDATE`) ; les autres attendent |

En PostgreSQL, l'isolation par défaut est `READ COMMITTED` : elle **n'empêche pas** le lost update. D'où la nécessité d'un mécanisme explicite.

**Les 3 solutions comparées**

| Solution | Requête générée | Comportement à 2 clients | Avantages | Inconvénients | Quand l'utiliser |
|---|---|---|---|---|---|
| **Verrou optimiste** (`@Version`) | `UPDATE chambres SET quantite=?, version=version+1 WHERE id=? AND version=?` | 1 réussit, l'autre a 0 ligne affectée → exception → **409** | Pas de verrou tenu, scalable, standard JPA, protège toute la ligne | Le client doit réessayer | ✅ **Ici** : la spec impose le 409 « réessayez » |
| **UPDATE atomique conditionnel** | `UPDATE chambres SET quantite = quantite - :q WHERE id = :id AND quantite >= :q` | 1 réussit, l'autre a 0 ligne → **409 « stock insuffisant »** | Aucun échec à rejouer, meilleur débit | Ne protège que cette colonne ; ne produit pas le 409 « réessayez » attendu | Boutique à fort trafic, panier |
| **Verrou pessimiste** (`@Lock(PESSIMISTIC_WRITE)`) | `SELECT … FOR UPDATE` | Le 2ᵉ **attend** puis réussit ou échoue sur stock | Aucun 409 de concurrence | Sérialise les accès, risque de deadlock et de timeout | Virements bancaires, stock critique faible volume |

**Pièges**

- `ObjectOptimisticLockingFailureException` est levée **au flush/commit**, pas à `save()`. Un `try/catch` autour de `save()` ne l'attrape pas. Deux options : `saveAndFlush()`, ou laisser l'exception remonter jusqu'au `@RestControllerAdvice` (recommandé).
- `@Version` ne s'incrémente que si l'entité est **modifiée**. Décrémenter `quantite` suffit.
- La spec ne met **pas** de `version` sur `reservations_hotel`. Un double-clic sur « Confirmer » fait donc passer deux requêtes par la vérification du statut. C'est la phase 6 qui rattrape ce trou, via l'idempotence du paiement. À savoir expliquer au jury.

**Critère de sortie** : deux `POST /api/reservations` simultanés sur la dernière chambre → un 201, un 409. La quantité ne devient jamais négative.

---

### Phase 5 — Exceptions globales et journal

**Objectif** : chaque situation de la section 7 de la spec donne le bon code et le bon format, et laisse une trace.

| Étape | Contenu |
|---|---|
| 5.1 | Hiérarchie d'exceptions métier (3 classes) |
| 5.2 | `GlobalExceptionHandler` : les 11 handlers |
| 5.3 | `JournalService` en `REQUIRES_NEW` + les 2 URI `/api/admin/erreurs` |

**Table des handlers**

| Exception Spring/JPA | Code | Situation de la spec |
|---|---|---|
| `RessourceIntrouvableException` | 404 | UUID inexistant |
| `ConflitMetierException` | 409 | Stock, statut incompatible, paiement refusé |
| `ObjectOptimisticLockingFailureException` | 409 | Donnée modifiée entre-temps |
| `MethodArgumentNotValidException` | 400 | Champ manquant ou invalide (+ liste des champs) |
| `MethodArgumentTypeMismatchException` | 400 | UUID mal formé dans l'URI (§8.3) |
| `HttpMessageNotReadableException` | 400 | JSON/XML cassé, corps vide (§8.4) |
| `HttpRequestMethodNotSupportedException` | 405 | Mauvais verbe |
| `HttpMediaTypeNotAcceptableException` | 406 | `Accept` non géré |
| `HttpMediaTypeNotSupportedException` | 415 | `Content-Type` non géré |
| `ServiceIndisponibleException` | 503 / 504 | Paiement absent ou trop lent |
| `Exception` | 500 | Message neutre, détail dans les logs |

**System design — la propagation de transaction**

Le problème : l'exception métier déclenche un `ROLLBACK`. Si le journal est écrit dans la même transaction, **il est effacé avec elle**.

| Propagation | Comportement | Verdict |
|---|---|---|
| `REQUIRED` (défaut) | Rejoint la transaction en cours → annulée avec elle | ❌ |
| `REQUIRES_NEW` | Ouvre une transaction indépendante, validée séparément | ✅ |
| Écriture depuis le handler | Le handler s'exécute **après** le rollback, donc hors transaction | ✅ aussi |

→ Les deux combinés : `JournalService` en `REQUIRES_NEW`, appelé depuis le handler.

**Pièges**

- **406 sans corps possible** : par définition, le format demandé n'est pas supporté, donc le corps d'erreur ne peut pas être sérialisé. Forcer `Content-Type: application/json` sur la `ResponseEntity` du handler.
- **Le journal peut masquer l'erreur d'origine** : si la base est tombée, l'écriture du journal lève une exception qui remplace l'erreur réelle. Envelopper dans un `try/catch` avec repli sur le log fichier.
- Écriture **synchrone** : elle ajoute de la latence à chaque erreur. Acceptable ici ; en production on passerait en `@Async` (au prix de pertes possibles).
- Un handler ne voit pas ce qui se passe **avant** le `DispatcherServlet` (d'où la décision D6 sur l'interceptor).

**Critère de sortie** : les 8 situations d'erreur de la spec produisent le bon code et une ligne dans `GET /api/admin/erreurs`.

---

### Phase 6 — Intégration du Payment Service (phase critique)

**Objectif** : confirmer et annuler en s'appuyant sur MS3, sans jamais laisser la base dans un état incohérent, quoi qu'il arrive au réseau.

| Étape | Contenu |
|---|---|
| 6.1 | `PaiementClient` + DTO + `RestClient` avec timeouts |
| 6.2 | `CalculateurMontant` |
| 6.3 | Resilience4j : Retry + CircuitBreaker + Fallback |
| 6.4 | `ConfirmationService` : découpage T1 → HTTP → T2 |
| 6.5 | Idempotence et rapprochement ; annulation avec remboursement |

#### 6.A — La règle d'or : jamais d'appel HTTP dans une transaction

| Approche | Conséquence |
|---|---|
| Une seule `@Transactional` autour de tout | ❌ La connexion et les verrous sont tenus pendant 2 à 7 secondes. Sous charge, le pool de connexions est épuisé et le service entier tombe |
| **T1 courte → HTTP hors transaction → T2 courte** | ✅ Aucune ressource base retenue pendant l'attente réseau |

#### 6.B — Le déroulement de la confirmation

```
T1  (transaction courte)
    charger la réservation · vérifier EN_ATTENTE · calculer le montant · COMMIT

HTTP (hors transaction, protégé par Retry + CircuitBreaker)
    POST {paiement.base-url}/api/paiements  { reservationId, montant }

T2  (transaction courte)
    recharger la réservation
    si toujours EN_ATTENTE → statut = CONFIRMEE, paiement_id = … · COMMIT
    si devenue ANNULEE entre-temps → compensation : demander le remboursement
```

Le `re-check` en T2 est indispensable : entre T1 et T2, plusieurs secondes se sont écoulées et la réservation a pu être annulée par un autre appel.

#### 6.C — Les cas de panne et leur traitement

| Réponse de MS3 | Interprétation | Réservation | Réponse au client |
|---|---|---|---|
| `201` + `statut: ACCEPTE` | Succès | → `CONFIRMEE` + `paiementId` | 200 |
| `201` + `statut: REFUSE` | **Refus métier, pas une erreur** | reste `EN_ATTENTE` | 409 « Paiement refusé » |
| `400` | Données rejetées | reste `EN_ATTENTE` | 400 + message |
| `409` « déjà payé » | **Le paiement existait déjà** → succès déguisé | → `CONFIRMEE` après rapprochement | 200 |
| `500` | Erreur interne | retry, puis abandon | 503 |
| Connexion refusée | MS3 arrêté | retry, puis abandon | 503 |
| Pas de réponse à temps | MS3 trop lent | abandon sur timeout, retry, puis abandon | 504 |
| Circuit ouvert | Trop d'échecs récents | **aucun appel** | 503 immédiat |

> ⚠️ **Le piège n°1 du projet** : un paiement refusé arrive en **`201`**, pas en `4xx`. Il faut lire le **corps** de la réponse, pas seulement le code HTTP.

#### 6.D — Idempotence : pourquoi rejouer un POST est sûr ici

Un `POST` n'est pas idempotent en général. Rejouer un paiement pourrait débiter deux fois.

Ce qui nous sauve : **la règle « pas de double paiement » de MS3** (§5.2 de sa spec : une réservation ne peut avoir qu'un seul paiement `ACCEPTE`). Donc :

| | |
|---|---|
| **Clé d'idempotence** | `reservationId` — elle existe déjà, il n'y a rien à ajouter |
| **Conséquence** | Un retry après timeout ne peut pas débiter deux fois : MS3 renvoie `409 « déjà payé »` |
| **Donc** | Un `409 « déjà payé »` n'est **pas** une erreur : c'est la preuve que le premier appel avait abouti |

**Le rapprochement (reconciliation)** — sur `409 « déjà payé »`, on récupère l'identifiant du paiement perdu :
```
GET {paiement.base-url}/api/paiements?reservationId={id}&statut=ACCEPTE
→ on en extrait l'id, on le pose dans paiement_id, on confirme
```
Sans cette étape, un simple timeout réseau laisse un client débité avec une réservation jamais confirmée. **C'est le point à présenter au jury comme le cœur du system design.**

#### 6.E — Règles de retry

| Rejouer | Ne jamais rejouer |
|---|---|
| Connexion refusée, timeout de connexion, timeout de lecture | `400`, `404` |
| `500`, `502`, `503`, `504` | `409` (on l'**interprète**, on ne le rejoue pas) |
| | `201` + `REFUSE` (c'est une réponse métier valide) |

Si on rejouait sur `4xx`, on tenterait 3 fois une opération dont on sait qu'elle échouera, en multipliant la latence pour rien.

#### 6.F — Ordre des mécanismes et budget de temps

Resilience4j applique par défaut : `Retry ( CircuitBreaker ( appel ) )`. **Chaque tentative** est donc comptée par le circuit breaker.

| Réglage | Valeur proposée | Raison |
|---|---|---|
| `connectTimeout` | 1 s | Détecter vite un service arrêté |
| `readTimeout` | 2 s | Au-delà, MS3 est considéré trop lent |
| `maxAttempts` | 3 | 1 appel + 2 reprises |
| `waitDuration` + `exponentialBackoff` | 200 ms, ×2 | Laisser le temps à MS3 de redémarrer sans marteler |
| **Pire cas** | **≈ 6,6 s** | `2 + 0,2 + 2 + 0,4 + 2`. Pour une démo plus vive, passer à `maxAttempts: 2` (≈ 4,2 s) |

| Circuit breaker | Valeur | Raison |
|---|---|---|
| `slidingWindowSize` | 10 | Fenêtre courte, réaction rapide |
| `minimumNumberOfCalls` | **5** | ⚠️ Le défaut est **100** : le circuit ne s'ouvrirait **jamais** pendant une démo |
| `failureRateThreshold` | 50 % | |
| `waitDurationInOpenState` | 10 s | Assez pour montrer le 503 immédiat, assez court pour enchaîner |
| `permittedNumberOfCallsInHalfOpenState` | 2 | Sonder sans rouvrir les vannes |
| `ignoreExceptions` | exceptions métier | ⚠️ Sinon un paiement refusé ferait ouvrir le circuit, alors que MS3 va parfaitement bien |

**États du circuit** : `CLOSED` (tout passe) → trop d'échecs → `OPEN` (rejet immédiat, sans appel) → après l'attente → `HALF_OPEN` (quelques appels de test) → succès → `CLOSED`.

#### 6.G — L'annulation : compensation

La spec (§5.3) tranche : si le remboursement échoue, la réservation est **quand même** `ANNULEE` et l'erreur part au journal pour traitement manuel.

C'est un choix de **cohérence à terme** (eventual consistency) assumé : on privilégie l'expérience client (l'annulation aboutit toujours) au prix d'un écart financier temporaire, réconcilié à la main. En production, on ajouterait une tâche planifiée qui rejoue les remboursements en échec.

→ La réponse renvoie `200` avec un champ `avertissement` quand le remboursement a échoué.

#### 6.H — Autres pièges

- **Prix non figé** : le montant est calculé à la confirmation avec le `prix_nuit` **courant**. Si le prix a changé depuis la réservation, le client paie le nouveau prix. La spec l'accepte ; en production on figerait le prix dans la réservation. À mentionner comme limite connue.
- **Nuits** : `ChronoUnit.DAYS.between(dateArrivee, dateDepart)` — jamais une soustraction de dates maison.
- **`@Retry` et `@CircuitBreaker` ne fonctionnent pas sur un appel interne à la même classe** : les annotations passent par un proxy AOP. `PaiementClient` doit être un bean séparé, appelé depuis `ConfirmationService`.
- **Signature du fallback** : mêmes paramètres que la méthode d'origine **plus** un `Throwable` final, sinon Resilience4j ne le trouve pas à l'exécution.
- **Contrat à négocier avec le Membre 3** (bloquant) :
  - le nom exact du paramètre de test qui force le refus (scénario 4) ;
  - la **simulation de lenteur n'existe pas dans la spec de MS3** (scénario 7). Soit il l'ajoute, soit on la simule autrement.

**Critère de sortie** : les scénarios 1, 4, 6 et 7 de la spec passent. MS3 arrêté → 503 après reprises, réservation toujours `EN_ATTENTE`. Un timeout suivi d'un retry ne produit jamais deux paiements.

---

### Phase 7 — Simulation de pannes

**Objectif** : pouvoir démontrer en direct les comportements de la phase 6, depuis Swagger.

| Étape | Contenu |
|---|---|
| 7.1 | `EtatSimulation` : 3 `AtomicBoolean` |
| 7.2 | `SimulationInterceptor` avec sa liste d'exclusions |
| 7.3 | `SimulationController` : `GET` et `PUT /api/admin/simulation` |

**System design — où intercepter**

| Emplacement | Portée | Le `@ControllerAdvice` s'applique ? | Verdict |
|---|---|---|---|
| `Filter` servlet | Avant Spring MVC | ❌ **Non** → format d'erreur cassé, pas de journal | ❌ |
| **`HandlerInterceptor`** (`preHandle`) | Dans le `DispatcherServlet` | ✅ Oui | ✅ **Retenu** |
| Aspect AOP sur les services | Couche métier | ✅ Oui | Rate les erreurs de niveau contrôleur |

**Les 3 pannes**

| Panne | Implémentation | Effet |
|---|---|---|
| Erreurs aléatoires | `ThreadLocalRandom.current().nextInt(100) < 30` → lève `ServiceIndisponibleException` | 503, journalisé |
| Lenteur | `Thread.sleep(3000)` | L'appelant qui a un timeout obtient un 504 |
| Indisponibilité | 503 sur toutes les URI métier | Maintenance simulée |

**Pièges**

- **Exclusions obligatoires** : `/api/admin/**` (sinon impossible de désactiver la panne — la spec l'exige), **et** `/actuator/health` (sinon le healthcheck Docker voit le service malade et le conteneur redémarre en boucle), plus `/swagger-ui/**` et `/v3/api-docs/**`.
- `Thread.sleep` **bloque un thread Tomcat**. Avec le pool par défaut (200), une rafale d'appels lents sature le serveur. C'est un bon sujet de discussion jury : la lenteur simulée reproduit fidèlement un vrai problème de production.
- L'état est **en mémoire** (la spec l'impose) : il est perdu au redémarrage. Utiliser `AtomicBoolean` et non un `boolean` nu, car plusieurs threads HTTP y accèdent.

**Critère de sortie** : scénario 5 de la spec — activer les erreurs aléatoires, appeler 10 fois, obtenir un mélange de succès et de 503 propres, puis désactiver via `/api/admin/simulation`.

---

### Phase 8 — Docker, santé et démonstration

**Objectif** : le service tourne en conteneur, redémarre seul, et les 9 scénarios de la spec sont rejouables.

| Étape | Contenu |
|---|---|
| 8.1 | `Dockerfile` multi-stage + `docker-compose.yml` avec healthcheck et `restart` |
| 8.2 | Mise en réseau avec le Payment Service du Membre 3 |
| 8.3 | Script de démonstration : les 9 scénarios, dans l'ordre |

**System design**

| Point | Décision | Raison |
|---|---|---|
| Image | Multi-stage : `maven:3.9-eclipse-temurin-17` → `eclipse-temurin:17-jre-alpine` | L'image finale ne contient pas Maven ni les sources |
| Démarrage ordonné | `depends_on: { db: { condition: service_healthy } }` | L'app ne démarre pas avant que Postgres accepte les connexions, sinon Flyway échoue |
| Redémarrage | `restart: unless-stopped` | |
| Santé | `healthcheck` sur `/actuator/health` | |
| Exposition Actuator | `include: health,info` uniquement | Ne pas exposer `/actuator/env` qui divulgue les identifiants de base |

**Pièges**

- ⚠️ **`restart` ne réagit pas au `healthcheck`.** Docker Compose redémarre un conteneur qui **s'arrête**, pas un conteneur marqué `unhealthy` (seul Swarm ou Kubernetes le font). Le scénario 9 de la spec (« faire planter le service et montrer qu'il redémarre seul ») fonctionne donc en tuant le processus, pas en le rendant malade. À formuler correctement devant le jury.
- **Réseau inter-services** : si MS3 est dans un autre projet `docker-compose`, les deux services ne se voient pas. Il faut un réseau `external` partagé, défini de la même façon chez les 4 membres. À caler en réunion d'équipe.
- Le `V2__seed.sql` doit être rejouable : `INSERT … ON CONFLICT (numero_chambre) DO NOTHING`.

**Critère de sortie** : `docker compose up` suffit à tout lancer ; les 9 scénarios de démonstration passent ; `docker kill` du conteneur app → il remonte seul.

---

## 5. Carte des risques, par ordre de gravité

| # | Risque | Phase | Parade |
|---|---|---|---|
| 1 | Client débité, réservation non confirmée (timeout) | 6 | Rapprochement sur `409 « déjà payé »` via `GET /api/paiements?reservationId=` |
| 2 | Le circuit breaker ne s'ouvre jamais en démo | 6 | `minimumNumberOfCalls: 5` (le défaut 100 est inatteignable) |
| 3 | Le `@TimeLimiter` ne fait rien | 6 | Timeouts sur le client HTTP, pas d'annotation |
| 4 | Paiement refusé pris pour un succès | 6 | Lire `statut` dans le corps du `201` |
| 5 | Quantité négative sous charge | 4 | `@Version` ; exception attrapée au commit, pas à `save()` |
| 6 | Journal effacé par le rollback | 5 | `REQUIRES_NEW` |
| 7 | Conteneur en boucle de redémarrage | 7 | Exclure `/actuator/health` de la simulation |
| 8 | Impossible de désactiver une panne | 7 | Exclure `/api/admin/**` |
| 9 | Le navigateur reçoit du XML | 0 | `defaultContentType(APPLICATION_JSON)` |
| 10 | Contrat de test du paiement non défini | 6 | À négocier avec le Membre 3 — **bloquant pour les scénarios 4 et 7** |

---

## 6. Ordre de travail avec Cursor

Une phase par session, un prompt par étape. À chaque fin de phase : vérifier le critère de sortie dans Swagger **avant** d'enchaîner.

| Ordre | Phase | Pourquoi à ce moment |
|---|---|---|
| 1 | 0 — Fondations | Rien ne compile sans les dépendances |
| 2 | 1 — Modèle | `validate` prouve l'alignement entités/schéma |
| 3 | 2 — Contrat d'API | Un contrat figé évite de refaire le métier |
| 4 | 3 — Chambres | Tranche verticale simple, pose le patron |
| 5 | 4 — Réservations + concurrence | Le métier, puis son bug n°1 |
| 6 | 5 — Exceptions + journal | Tous les codes de la section 7 |
| 7 | **6 — Paiement résilient** | **Le cœur du projet** — à traiter reposé |
| 8 | 7 — Simulation | Ne sert qu'à démontrer la phase 6 |
| 9 | 8 — Docker + démo | Mise en scène finale |

**Les 3 points à savoir défendre devant le jury**

1. Pourquoi l'appel HTTP est **hors** transaction, et comment T1/T2 remplacent une transaction distribuée.
2. Pourquoi `reservationId` suffit comme clé d'idempotence, et pourquoi un `409 « déjà payé »` est un **succès**.
3. Pourquoi le verrou optimiste plutôt que l'`UPDATE` atomique ou le verrou pessimiste.
