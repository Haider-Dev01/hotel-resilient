# Corrections, conformité et améliorations

## 1. Diagnostic Maven de l’étape 1 (avant toute modification)

### `.\mvnw.cmd clean compile`

```text
[INFO] --- clean:3.4.1:clean (default-clean) @ hotel-resilient ---
[INFO] Deleting C:\Users\Haider\Desktop\3eme\hotel_resilient\target
[INFO] --- resources:3.3.1:resources (default-resources) @ hotel-resilient ---
[INFO] Copying 2 resources from src\main\resources to target\classes
[INFO] --- compiler:3.13.0:compile (default-compile) @ hotel-resilient ---
[INFO] Compiling 60 source files with javac [debug parameters release 17] to target\classes
[INFO] BUILD SUCCESS
[INFO] Total time:  8.742 s
```

### `.\mvnw.cmd test`

```text
[INFO] --- compiler:3.13.0:testCompile (default-testCompile) @ hotel-resilient ---
[INFO] Compiling 10 source files with javac [debug parameters release 17] to target\test-classes
[INFO] -------------------------------------------------------
[INFO]  T E S T S
[INFO] -------------------------------------------------------
[INFO] Running com.soa.hotel.chambre.ChambreApiTest                 -> Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
[INFO] Running com.soa.hotel.contrat.ContratApiValidationTest       -> Tests run: 2, Failures: 0, Errors: 0, Skipped: 0
[INFO] Running com.soa.hotel.erreur.GestionErreursTest              -> Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
[INFO] Running com.soa.hotel.HotelResilientApplicationTests         -> Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
[INFO] Running com.soa.hotel.paiement.CalculateurMontantTest        -> Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
[INFO] Running com.soa.hotel.reservation.ConfirmationPaiementTest   -> Tests run: 7, Failures: 0, Errors: 0, Skipped: 0
[INFO] Running com.soa.hotel.reservation.ReservationConcurrenceTest -> Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
[INFO] Running com.soa.hotel.reservation.ReservationMachineEtatsTest-> Tests run: 2, Failures: 0, Errors: 0, Skipped: 0
[INFO] Running com.soa.hotel.reservation.StatutReservationTest      -> Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
[INFO] Running com.soa.hotel.simulation.SimulationTest              -> Tests run: 6, Failures: 0, Errors: 0, Skipped: 0
[INFO] Results:
[INFO] Tests run: 23, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
[INFO] Total time:  01:25 min
```

## 2. Ce qui était réellement cassé vs bruit d’IDE

| Entrée du panneau Problems | Verdict | Action |
|---|---|---|
| `journal/JournalRepository.java` (lignes 9–10) | **Bruit d’IDE (faux positif)** : le fichier sur disque ne contient qu’une seule interface propre et Maven compile sans erreur | Aucune modification nécessaire |
| `contrat/ContratApiValidationTest.java` (ligne 28) | **Bruit d’IDE (faux positif)** : les accolades étaient déjà complètes et les 2 tests compilaient et passaient | Complété à l’étape 4 avec les 3 tests de conformité |
| `config/OpenApiConfig.java` (5× `io.swagger cannot be resolved`) | **Faux positif d’IDE** : `pom.xml` contient bien `springdoc-openapi-starter-webmvc-ui:2.7.0`, les imports sont bien `io.swagger.v3.oas.models.*` et `.\mvnw.cmd clean compile` passe | Aucune modification ; relancer *Java: Clean Java Language Server Workspace* dans l’IDE |
| `erreur/GestionErreursTest.java` (`import java.math.BigDecimal`) | **Seul défaut réel** (import inutilisé) | Import retiré ; `.\mvnw.cmd clean compile` → `BUILD SUCCESS` |

## 3. Les trois tests de conformité (`ContratApiValidationTest`)

Aucun des trois tests n’a révélé de défaut caché dans l’application : les trois ont passé dès la première exécution.

| # | Test ajouté | Ce qui est vérifié | Résultat |
|---|---|---|---|
| 4.1 | `allerRetourJsonEtXmlSurChambres` | 4 combinaisons `Content-Type` × `Accept` (`JSON→JSON`, `XML→JSON`, `JSON→XML`, `XML→XML`) sur `POST /api/chambres` puis `GET /api/chambres` ; racine `<chambre>` sur le 201 ; racine `<page>` avec un unique wrapper `<content>` (liste non aplatie) sur le 200 | **Vert** (aucun défaut) |
| 4.2 | `tailleDePageEstBorneeACent` (§8.7) | `GET /api/chambres?size=1000000` → 200 avec `size: 100` (borné par `spring.data.web.pageable.max-page-size: 100`) | **Vert** (aucun défaut) |
| 4.3 | `nomClientDeDixMilleCaracteresRenvoie400AuFormatCommun` (§8.8) | `POST /api/reservations` avec `nomClient` de 10 000 caractères → **400** au format commun `{timestamp, status, error, message, path}` (intercepté par `@Size(max = 200)`, jamais 500 PostgreSQL) | **Vert** (aucun défaut) |

## 4. Observabilité du circuit breaker (`/actuator/circuitbreakers`)

Configuration ajoutée dans `src/main/resources/application.yml` :

```yaml
management:
  endpoints:
    web:
      exposure:
        include: health,info,circuitbreakers,circuitbreakerevents
  health:
    circuitbreakers:
      enabled: true
```

Exposition strictement limitée à ces 4 endpoints (jamais `*`, `/actuator/env` reste inaccessible).

Réponses observées sur le conteneur Docker reconstruit :
- `GET /actuator/health` → `{"status":"UP"}`
- `GET /actuator/circuitbreakers` → `{"circuitBreakers":{"paiement":{"failureRate":"-1.0%","slowCallRate":"-1.0%","failureRateThreshold":"50.0%","slowCallRateThreshold":"100.0%","bufferedCalls":0,"failedCalls":0,"slowCalls":0,"slowFailedCalls":0,"notPermittedCalls":0,"state":"CLOSED"}}}`
- `GET /actuator/circuitbreakerevents` → `{"circuitBreakerEvents":[]}`
- `GET /api/chambres` avec `Accept: application/xml` → `<page><content><content>…</content>…</content><page>0</page><size>20</size><totalElements>3</totalElements><totalPages>1</totalPages></page>`

Vérifié aussi en test automatisé dans `HotelResilientApplicationTests.actuatorExposeHealthEtCircuitBreaker`.

## 5. Nouvelle procédure du scénario 9 (redémarrage automatique)

`docker kill` (comme `docker stop`) vient de la CLI Docker : le démon marque l’arrêt comme volontaire et ignore alors la politique de redémarrage. En envoyant `kill 1` **depuis l’intérieur** du conteneur, le démon ne pose pas cet indicateur et `restart: unless-stopped` relance le conteneur.

Procédure mise à jour dans `docs/demo.md`, `docs/phase8.md` et `docs/conformite.md` :

```bash
docker exec hotel_resilient_app kill 1
docker inspect -f '{{.RestartCount}}' hotel_resilient_app
docker compose ps
```

Observation réelle après `docker compose down -v && docker compose up --build -d` :
- Avant `kill 1` : `RestartCount=0`
- 3 s après `docker exec hotel_resilient_app kill 1` : `RestartCount=1`, `Status=running`
- 19 s après : `hotel_resilient_app` → `Up 19 seconds (healthy)`, `RestartCount=1` ; `hotel_resilient_db` → `healthy`

## 6. Compte de tests final

`.\mvnw.cmd clean verify` → **BUILD SUCCESS** : **27 tests, 0 échec, 0 erreur, 0 ignoré** (23 initiaux + 3 tests de conformité dans `ContratApiValidationTest` + 1 test Actuator dans `HotelResilientApplicationTests`).
