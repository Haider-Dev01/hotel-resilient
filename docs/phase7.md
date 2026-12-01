# Phase 7 — Simulation de pannes

## Pourquoi un `HandlerInterceptor` et pas un `Filter`

Décision D6. Un `Filter` servlet s’exécute **avant** le `DispatcherServlet`. L’exception n’atteint jamais le `@RestControllerAdvice` : le client recevrait une page d’erreur du conteneur, et **aucune** ligne ne serait écrite au journal.

Un `HandlerInterceptor.preHandle` s’exécute **dans** `DispatcherServlet.doDispatch`. Chemin de l’exception :

```
requête /api/**
  → DispatcherServlet.doDispatch
    → SimulationInterceptor.preHandle
      → throw ServiceIndisponibleException(503)
    ← doDispatch attrape l’exception
      → HandlerExceptionResolver
        → GlobalExceptionHandler.serviceIndisponible
          → journal REQUIRES_NEW + {timestamp, status, error, message, path}
```

Conséquence : le 503 arrive **au format commun** et est **journalisé automatiquement**. L’intercepteur ne journalise pas — ce serait un doublon avec la Phase 5.

Un aspect AOP sur les services aurait aussi atteint le handler, mais il raterait les erreurs de niveau contrôleur. Non retenu.

## URI exclues

Enregistrement : `addPathPatterns("/api/**").excludePathPatterns("/api/admin/**")`.  
Limiter à `/api/**` sort d’un coup Swagger et Actuator, qui ne sont pas sous `/api`.

| URI | Si elle était touchée |
|---|---|
| `/api/admin/**` (`/simulation`, `/erreurs`) | **Impossible de désactiver la panne.** La spec l’exige : en indisponibilité, l’admin reste joignable |
| `/swagger-ui/**`, `/v3/api-docs/**` | Swagger UI cesserait de se charger. Unique interface de démo (Postman interdit) |
| `/actuator/health` | Le healthcheck Docker verrait le conteneur malade ; tout `depends_on: service_healthy` casserait, et Compose pourrait le croire en panne alors que c’est volontaire |

## Les trois pannes (observées)

État **en mémoire** (`AtomicBoolean`, jamais en base) — perdu au redémarrage. Réglages dans `application.yml` : `taux-erreur: 30`, `lenteur-ms: 3000` (doit dépasser le `readTimeout` de 2 s).

Ordre dans `preHandle` : **indisponible** → **pannes aléatoires** → **lenteur**. Inutile de dormir 3 s avant un 503.

| Panne | Effet observé | Admin |
|---|---|---|
| `indisponible` | `GET /api/chambres` → **503** `{timestamp, status, error, message, path}` immédiat | `GET /api/admin/simulation` **200**, `PUT` remet à zéro, `GET /api/admin/erreurs` **200** |
| `pannesAleatoires` | Sur 20 appels : mélange 200 / 503 (~30 %) | inchangé |
| `lenteur` | Réponse **≥ 3000 ms**, puis 200 | inchangé |

Après un 503 simulé, `GET /api/admin/erreurs?codeHttp=503` contient `GET /api/chambres — Service temporairement indisponible`.

Swagger tag **Simulation** : `GET` / `PUT /api/admin/simulation`. Le `PUT` remplace l’état **complet** (trois booléens obligatoires).

`mvnw test -Dtest=SimulationTest` : **6/6, BUILD SUCCESS**. `@AfterEach` remet les trois drapeaux à `false` (singleton partagé).

## `Thread.sleep` et le pool Tomcat

`Thread.sleep` **bloque un thread Tomcat** (pool par défaut : 200). Une rafale en mode lenteur sature le serveur : les requêtes suivantes attendent un thread libre.

Ce n’est **pas** un défaut à corriger. C’est une reproduction fidèle d’un vrai problème de production (I/O bloquant, pool saturé), et un bon sujet devant le jury : en prod on préférerait un délai asynchrone, ici on veut que ça se voie.

`InterruptedException` : le drapeau d’interruption est restauré (`Thread.currentThread().interrupt()`) avant de continuer.

## Scénario 7 de la spec (lenteur de MS3)

Le scénario « rendre le paiement lent → 504 » exige que **MS3** soit lent. La simulation de MS4 ne peut pas le produire, et la spec de MS3 ne prévoit pas d’interrupteur de lenteur.

**Option retenue : 1** — le Membre 3 ajoute un interrupteur de lenteur chez lui (quelques lignes, miroir de celui-ci, `sleep` > 2 s pour déclencher notre `readTimeout`). À caler en réunion.

Fallbacks si MS3 n’est pas modifié :

2. Pendant la démo, pointer `paiement.base-url` vers une adresse qui accepte la connexion sans répondre.
3. Contrôleur bouchon `@Profile("demo")` dans MS4, `/api/paiements` + `sleep`, vers lequel `paiement.base-url` pointe le temps de la démo.

Rien n’est codé ici.

## Suite (Phase 8, pas commencée)

Dockerfile multi-stage, `docker-compose.yml` (healthcheck `/actuator/health`, `depends_on: service_healthy`, `restart: unless-stopped`), réseau avec MS3, script des 9 scénarios de démonstration.
