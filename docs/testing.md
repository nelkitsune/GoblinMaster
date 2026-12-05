# Pruebas del backend

> **Estado:** Fase 4 ejecutada (2026-12-05). Los hallazgos de la Fase 3 están corregidos y sus tests pasan. Los resultados están en la sección 3.

## 1. Cómo correrlas

| Comando | Qué ejecuta | Requisitos |
|---|---|---|
| `./mvnw test` | Tests unitarios (`*Test`): Mockito, sin base de datos | JDK 21 |
| `./mvnw verify` | Unitarios + integración (`*IT`) + cobertura | Docker Desktop corriendo |
| `./mvnw verify -DskipITs` | Solo los unitarios, con cobertura | JDK 21 |
| `./mvnw verify -DexcludedGroups=none -Dgroups=hallazgo` | Solo los tests de bugs conocidos (`@Tag("hallazgo")`). Después de la Fase 4 no queda ninguno | Docker |

**Cobertura (JaCoCo):**

| Informe | Ruta |
|---|---|
| Unitarios | `target/site/jacoco/index.html` |
| Integración | `target/site/jacoco-it/index.html` |
| Combinado | `target/site/jacoco-merged/index.html` |

### Infraestructura

- **Base de datos:** los tests de integración extienden `support/AbstractIntegrationTest`. Esa clase levanta un **MySQL 8.0 vacío en Docker** con Testcontainers, compartido por toda la corrida, y Spring lo conecta solo con `@ServiceConnection`.
  - Al arrancar, Flyway aplica **todas** las migraciones, así que cada corrida también prueba la instalación desde cero. Después Hibernate valida el esquema (`ddl-auto=validate`).
  - No se usa la base de desarrollo ni la de E2E.
- **Perfil `test`:** está en `src/test/resources/application-test.properties`, con secretos de prueba y Cloudinary falso. No lee el `.env`.
- **Docker 29 o posterior:** rechaza la API 1.32 que docker-java usa por defecto, así que `src/test/resources/docker-java.properties` fija `api.version=1.44`.
- **Datos:** cada test crea los suyos con nombres únicos (`it-<uuid>@example.com`), así que no hace falta limpiar entre tests.
- **`support/TestApi`:** atajos para registrar usuarios (y ADMIN), crear campañas, unirse y hacer peticiones con o sin sesión. El token se toma de la cookie `gm_session` y se manda como `Bearer`, que no necesita CSRF; los tests SE-* prueban la cookie y el CSRF por separado.
- **Límite de intentos:** el perfil `test` sube los límites por IP, porque todos los tests registran usuarios desde la misma IP. El límite por email queda en 5 y lo prueba SE-05.
- **Bugs conocidos:** los tests con `@Tag("hallazgo")` afirman el comportamiento **correcto** y hoy fallan. El `pom.xml` los excluye por defecto (`<excludedGroups>hallazgo</excludedGroups>`), así la suite queda en verde y los pendientes siguen a la vista. En la Fase 4, al corregir cada uno, se le quita la etiqueta.

## 2. Matriz de casos

**Tipo:** U = unitario (Mockito) · I = integración (MockMvc + MySQL en contenedor).

**Actores:**

| Actor | Quién es |
|---|---|
| ANON | Sin sesión |
| USER | Usuario común |
| MEMBER | Jugador de la campaña |
| OWNER | Director de la campaña |
| OTHER | Usuario ajeno a la campaña |
| ADMIN | Administrador |

### 2.1 Autenticación y sesión

| ID | Caso | Tipo | Esperado |
|---|---|:-:|---|
| AU-01 | Registro válido | I | 201 con el usuario. La contraseña se guarda hasheada con BCrypt |
| AU-02 | Registro con email duplicado, o con el mismo email en otras mayúsculas | I | 409 |
| AU-03 | Registro con contraseña débil, email inválido o campos vacíos | I | 400 con `fieldErrors`, en el idioma de `Accept-Language` |
| AU-04 | Login válido | I | 200 con el usuario; el token va en la cookie, no en el cuerpo |
| AU-05 | Login con contraseña incorrecta, email inexistente o usuario desactivado | I | 401 con el **mismo** mensaje en los tres casos |
| AU-06 | `GET /auth/me` sin token, con token mal formado, con firma alterada o vencido | I | 401 |
| AU-07 | Token de un usuario desactivado después de emitido | I | 401 |
| AU-08 | `JwtService`: generar, validar y detectar vencimiento | U | Las reglas se cumplen |
| AU-09 | Email con mayúsculas en el login | I | Encuentra al usuario |
| AU-14 | Registro sin `acceptTerms` o con `false` | I | 400 con `fieldErrors.acceptTerms` y sin crear la cuenta; con `true`, guarda `terms_version` (= `app.legal.terms-version`) y `terms_accepted_at` |
| SE-01 | Cookies de la sesión | I | `gm_session` `HttpOnly` y `SameSite=Lax`; `gm_auth` legible; `XSRF-TOKEN` presente |
| SE-02 | Escritura con la cookie y sin `X-XSRF-TOKEN` | I | 403; con la cabecera, 200. El `XSRF-TOKEN` no se rota en cada respuesta |
| SE-03 | `POST /auth/logout` | I | El mismo token deja de valer (401) en cualquier dispositivo |
| SE-04 | Logout sin sesión | I | 204 |
| SE-05 | Cinco logins fallidos para un email | U + I | El sexto, aun con la contraseña correcta, da 429 con `Retry-After`. Límites por IP y por email, y ventana que se libera con el tiempo |

### 2.2 Usuarios y perfil

| ID | Caso | Tipo | Esperado |
|---|---|:-:|---|
| US-01 | `PATCH /api/users/me` con un username nuevo | I | 200 |
| US-02 | `PATCH /api/users/me` con `role`, `email` o `id` en el cuerpo | I | Se ignoran: no hay asignación masiva |
| US-03 | `PATCH /api/users/me/preferences` con `locale=fr` | I | 400 |
| US-04 | Endpoints de administración de usuarios como USER | I | 403 |
| US-05 | Avatar: archivo de más de 5 MB, tipo no permitido o extensión falsa | U/I | 413 o 400 |
| US-06 | Un ADMIN no puede desactivarse a sí mismo | U | 400 |
| US-07 | Baja de la propia cuenta (`DELETE /api/users/me`) | I | Contraseña incorrecta: 400. Correcta: 204, sesión cerrada, datos anonimizados y email libre para registrarse otra vez. Un ADMIN no puede reactivarla. Las campañas pasan al jugador más antiguo o se archivan. El contenido casero se borra, aunque sea prerrequisito de otra dote. Los personajes pasan al director o se borran |

### 2.3 Campañas, miembros y código de invitación

| ID | Caso | Tipo | Esperado |
|---|---|:-:|---|
| CA-01 | Crear una campaña: el creador queda como OWNER | I | 201 |
| CA-02 | `GET /campaigns/{id}` como OTHER o como ANON | I | 403 / 401 |
| CA-03 | `PATCH` y `DELETE` como MEMBER | I | 403 |
| CA-04 | Unirse con un código válido | I | 200, queda como PLAYER |
| CA-05 | Unirse con un código inexistente o el de una campaña archivada | I | 404 o 400 |
| CA-06 | Unirse dos veces | I | 409 |
| CA-07 | `listMembers` y `GET /campaigns/{id}` como MEMBER: **no** exponen los emails de otros | I | Solo el propio email |
| CA-08 | El OWNER agrega a un miembro: por `userCode` sí, por `userId` no | I | 204 / 400 |
| CA-09 | Transferir la dirección a un miembro y a alguien que no es miembro | I | 200 / 404 |
| CA-10 | Quitar al OWNER | I | 400 |
| CA-11 | Campaña archivada: XP, edición, quitar miembros, habilitar contenido | I | 409; la lectura sigue y reactivar funciona |
| CA-12 | Filtros `status` y `name` del listado | I | Solo las campañas propias |
| CA-13 | Id inexistente | I | 404 |
| CA-14 | Un jugador deja la campaña; el director no puede | I | 204 / 400 |
| CA-15 | Regenerar el código de invitación | I | Solo el OWNER; el código anterior deja de valer |

### 2.4 Personajes y experiencia

| ID | Caso | Tipo | Esperado |
|---|---|:-:|---|
| PE-01 | IDOR: OTHER lee, edita o borra un personaje ajeno | U + I | 403 o 404 |
| PE-02 | El OWNER asigna un personaje a un usuario que no juega en sus campañas | I | 404, igual que si no existiera |
| PE-03 | PG < 1 o iniciativa fuera de rango | I | 400 |
| PE-04 | Registrar XP: el autor sale del token, no del cuerpo | I | `createdByUserId` es el del OWNER |
| PE-05 | MEMBER intenta registrar XP | I | 403 |
| PE-06 | XP ≤ 0 | I | 400 |
| PE-07 | Paginación del registro de XP con `size` enorme | I | Se limita a 100 |

### 2.5 Compendio y contenido casero

| ID | Caso | Tipo | Esperado |
|---|---|:-:|---|
| CO-01 | Buscar un conjuro o una dote por su nombre en inglés o en español, con cualquiera de los dos idiomas de interfaz | I | La encuentra |
| CO-02 | `?lang=en` y `Accept-Language` | I | `contentLocale` correcto, con *fallback* campo por campo |
| CO-03 | Crear un conjuro, una dote o una regla casera como USER | I | 201, con `ownerUserId` propio |
| CO-04 | Crear contenido oficial como USER (`official: true` o `/rules/official`) | I | 403 |
| CO-05 | OTHER lee contenido casero ajeno no habilitado | I | 404 |
| CO-06 | MEMBER lee contenido casero habilitado en su campaña | I | 200 |
| CO-07 | Editar o borrar contenido casero ajeno | I | 403 |
| CO-07b | Un ADMIN edita y borra una regla casera ajena (moderación, igual que conjuros y dotes) | I | 200 / 204 |
| CO-08 | `/{id}/translations` como ANON, OTHER y dueño | I | 401 / 403 / 200 |
| CO-09 | Crear sin ningún idioma con nombre | I | 400 |
| CO-09b | Texto más largo que el máximo (`description` de 50.001 caracteres en una regla) | I | 400; con 50.000, 201 |
| CO-10 | Borrar una dote que es prerrequisito de otra | I | 409 |
| CO-11 | Habilitar en una campaña contenido casero que no es propio | I | 403 |
| CO-12 | Página de dotes con `size>50` | I | 400 |
| CO-13 | Importador idempotente: dos corridas dejan los mismos conteos | I | Iguales |
| CO-14 | Búsqueda de conjuros con `limit`: devuelve como máximo N, primero los nombres que empiezan con `q` (sin importar acentos), `X-Total-Count` con el total; sin `limit`, todas las coincidencias | I | Sí |
| PF-02 | Sin N+1: el listado de campañas y la lista de miembros hacen la misma cantidad de consultas SQL con pocas y con muchas filas (estadísticas de Hibernate) | I | Sí |

### 2.6 Errores y formato

| ID | Caso | Tipo | Esperado |
|---|---|:-:|---|
| ER-01 | Toda respuesta de error trae `timestamp`, `status`, `error`, `message` y `path` | I | Sí |
| ER-02 | JSON mal formado | I | 400 sin detalle interno |
| ER-03 | Tipo de parámetro inválido (`/campaigns/abc`) | I | 400 |
| ER-04 | Error inesperado | I | 500 genérico, sin *stack trace* |
| ER-05 | Mensajes en inglés con `Accept-Language: en` | I | Sí |

### 2.7 Base de datos

| ID | Caso | Tipo | Esperado |
|---|---|:-:|---|
| DB-01 | Instalación limpia: todas las migraciones (hoy V1–V51) sobre una base vacía y `validate` OK | I | ✅ **Pasa** (`GoblinMasterApplicationIT`) |
| DB-02 | Restricciones: un solo OWNER por campaña, `user_code` único, nivel de conjuro entre 0 y 9 | I | La base rechaza el dato |
| DB-03 | Borrar un conjuro o una dote borra en cascada sus traducciones y niveles | I | Sí |
| DB-04 | Restricciones de V51 insertando por JDBC, sin pasar por la API: iniciativa base fuera de -100..100, XP de sesión mayor a 10.000.000, `token_version` negativo | I | La base rechaza el dato (error 3819 de MySQL) |

### 2.8 Cabeceras de seguridad y CORS

| ID | Caso | Tipo | Esperado |
|---|---|:-:|---|
| SE-JWT | Token sin firma (`alg: none`), token con el contenido alterado, firma siempre HS256 aunque la clave sea larga | U | Los dos primeros se rechazan; la cabecera dice HS256 |
| SH-03 | Toda respuesta de la API lleva CSP `default-src 'none'; frame-ancestors 'none'`, `nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, `Permissions-Policy` y `Cache-Control: no-store` | I | Sí |
| SH-04 | HSTS solo en respuestas por https | I | Sí |
| SH-05 | Una escritura con `Origin` ajeno recibe 403; con el origen del front llega al controlador | I | 403 / 401 por credenciales |
| SH-06 | El preflight CORS solo se acepta para el origen configurado, con credenciales | I | 403 / 200 |

Los casos SH-01, SH-02, SH-07 y SH-08 (CSP del front) están en `globinMasterFront/docs/testing.md`.

### 2.9 Producción (Fase 8)

| ID | Caso | Tipo | Esperado |
|---|---|:-:|---|
| PR-01 | `/actuator/health` (y `liveness`/`readiness`) responde sin sesión y sin detalles internos | I | 200 `UP`, sin `components` ni `db` |
| PR-02 | El resto de Actuator no existe: `/actuator`, `/env`, `/beans`, `/heapdump` | I | 401 anónimo; 404 con sesión |
| PR-03 | Con `app.auth.cookie-secure=true`, las tres cookies llevan `Secure`; `XSRF-TOKEN` además `SameSite=Lax` | I | Sí |
| PR-04 | Compose de producción completo en local: HTTPS, puertos, TLS hacia MySQL, cookies, CSRF, `X-Forwarded-For` falso, importación, copias y restauración | Manual | Ver `docs/despliegue.md`, sección 12 |

## 3. Resultados

### 3.1 Corridas

| Fecha | Comando | Resultado |
|---|---|---|
| 2026-12-05 (Fase 2) | `./mvnw verify` | ✅ 19 unitarios + 1 de integración (DB-01) |
| 2026-12-05 (Fase 3) | `./mvnw verify` | ✅ **28 unitarios + 42 de integración, 0 fallos** (`BUILD SUCCESS`) |
| 2026-12-05 (Fase 3) | `./mvnw verify -DexcludedGroups=none -Dgroups=hallazgo` | ❌ **7 de 7 fallan, como se esperaba**: confirman los hallazgos de la tabla 3.3 |
| 2026-12-05 (Fase 4) | `./mvnw verify` | ✅ **34 unitarios + 62 de integración, 0 fallos**. Los 7 tests de hallazgos pasan y ya no llevan la etiqueta |
| 2026-12-05 (Fase 5) | `./mvnw verify` | ✅ **37 unitarios + 70 de integración, 0 fallos**, con Spring Boot 3.5.16, jjwt 0.13.0 y V51 |
| 2026-12-05 (Fase 6) | `./mvnw verify` | ✅ **37 unitarios + 73 de integración, 0 fallos** (CO-14 y PF-02). Prueba de control de PF-02: con `default_batch_fetch_size=1`, la lista de miembros pasa de 6 a 12 consultas y el test falla |
| 2026-12-05 (Fase 7) | `./mvnw verify` | ✅ **37 unitarios + 74 de integración, 0 fallos** (AU-14, V52 aplicada sobre la base vacía) |
| 2026-12-05 (Fase 8) | `./mvnw verify` | ✅ **37 unitarios + 77 de integración, 0 fallos** (PR-01..03, con Actuator) |
| 2026-12-05 (Fase 8) | Compose de producción en local (PR-04) | ✅ Todas las comprobaciones de `docs/despliegue.md` §12 |

| Clase | Tipo | Tests | Casos |
|---|:-:|:-:|---|
| `JwtServiceTest` | U | 8 | AU-08, SE-JWT |
| `AuthRateLimiterTest` | U | 4 | SE-05 |
| `CloudinaryServiceTest` | U | 6 | US-05 |
| `CampaignAccessServiceTest`, `CharacterServiceTest` | U | 9 | PE-01 (previos) |
| `LangParamLocaleResolverTest`, `LocalizedTest`, `OfficialContentImporterTest` | U | 10 | i18n e importador (previos) |
| `GoblinMasterApplicationIT` | I | 1 | DB-01 |
| `SecurityHeadersIT` | I | 4 | SH-03..06 |
| `SchemaConstraintsIT` | I | 3 | DB-04 |
| `AuthIT` | I | 22 | AU-01..07, AU-09, AU-14, SE-01..05, US-01..04, US-06, ER-01..03, ER-05 |
| `AccountDeletionIT` | I | 5 | US-07 |
| `CampaignIT` | I | 17 | CA-01..15, PE-04..07 |
| `CharacterIT` | I | 4 | PE-01..03 |
| `ContentIT` | I | 16 | CO-01..14, CO-07b, CO-09b, DB-02, DB-03 |
| `QueryCountIT` | I | 2 | PF-02 |
| `ProductionConfigIT` | I | 3 | PR-01..03 |

Las cantidades son las de la Fase 8.

### 3.2 Cobertura (JaCoCo, corrida completa)

| Informe | Fase 3: líneas | Fase 3: ramas | Fase 4: líneas | Fase 4: ramas | Fase 5: líneas | Fase 5: ramas | Fase 6: líneas | Fase 6: ramas |
|---|:-:|:-:|:-:|:-:|:-:|:-:|:-:|:-:|
| Solo unitarios | 12,2 % | 14,0 % | 13,9 % | 18,2 % | 13,7 % | 18,3 % | 13,6 % | 18,1 % |
| Solo integración | 73,6 % | 53,0 % | 77,6 % | 54,2 % | 78,2 % | 54,6 % | 78,4 % | 54,8 % |
| **Combinado** | **76,3 %** | **58,1 %** | **79,6 %** | **63,4 %** | **80,3 %** | **64,0 %** | **80,5 %** | **64,2 %** |

Fase 7: solo unitarios 13,5 % de líneas y 18,1 % de ramas; solo integración 78,4 % y 54,8 %; **combinado 80,5 % y 64,1 %**.

Fase 8: solo unitarios 13,5 % de líneas y 18,0 % de ramas; solo integración 78,5 % y 54,6 %; **combinado 80,6 % y 63,9 %**.

### 3.3 Fallos reales encontrados

Encontrados en la Fase 3 y **corregidos en la Fase 4**. Cada test pasa y ya no lleva `@Tag("hallazgo")`.

| Test | Hallazgo | Qué pasaba |
|---|---|---|
| `CA07_unJugadorNoVeLosEmailsDeLosDemas` | S5 | `GET /campaigns/{id}/members` y `GET /campaigns/{id}` le muestran a un jugador el email del director y de los demás |
| `CA08_elOwnerNoPuedeAgregarAUnUsuarioCualquieraPorSuId` | S4 | `POST /campaigns/{id}/members {userId}` agrega a cualquier usuario sin su consentimiento (204) |
| `CA11_unaCampanaArchivadaEsDeSoloLectura` | N1 | Una campaña archivada acepta registros de XP (201) |
| `PE02_noSeAsignaUnPersonajeAQuienNoEsMiembroDeLaCampana` | S6 / N2 | Se puede crear un personaje asignado a un usuario que no es miembro de ninguna campaña del director (201) |
| `PE07_laPaginacionDelRegistroDeXpTieneLimite` | Bajo | `?size=100000` se acepta sin tope |
| `CO08b_anonimoRecibe401` | S12 | Un anónimo recibe 403 en lugar de 401 |
| `rechazaUnArchivoQueNoEsImagenAunqueDigaSerlo` | S10 | Un archivo de texto con `Content-Type: image/png` pasa la validación |

**No hubo fallos inesperados:** todo lo demás se comporta como dice la matriz. En particular se confirmó que:
- el login no distingue si el email existe, si la contraseña es incorrecta o si la cuenta está desactivada;
- un token vencido, adulterado o de una cuenta desactivada recibe 401;
- no hay asignación masiva de `role` ni de `email`;
- el autor del registro de XP sale del token;
- la búsqueda funciona en los dos idiomas;
- el importador es idempotente (dos corridas dejan los mismos conteos, con más de 1000 conjuros).

### 3.4 No automatizado

| Caso | Motivo |
|---|---|
| ER-04 (500 genérico sin *stack trace*) | Ningún endpoint falla a propósito. `GlobalExceptionHandler` ya manda las excepciones no previstas (incluidas `IllegalStateException` e `IllegalArgumentException` ajenas al negocio) a un 500 o 400 genérico con log, revisado a mano |
| US-05 (subida de imagen, de punta a punta) | Necesita Cloudinary real. La validación se prueba como unitario |
| DB-02 | Solo se prueba que `user_code` es único. El OWNER único (`uq_cm_single_owner`) y el nivel de conjuro (`chk_scl_level`) se verificaron en el esquema en la Fase 5 (ver `docs/seguridad.md`); las restricciones nuevas de V51 sí tienen test (DB-04) |
