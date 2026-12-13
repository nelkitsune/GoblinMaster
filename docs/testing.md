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
| RC-01 | Últimas campañas usadas (`POST /{id}/opened`, `GET /recent`): orden por apertura, `limit`, `lastOpenedAt` y `membersCount` | I | De la más reciente a la más vieja |
| RC-02 | Marcar como abierta siendo OTHER, ANON o con un id inexistente; `/recent` como ANON | I | 403 / 401 / 404, y no se escribe nada |
| RC-03 | Cada usuario ve solo sus aperturas | I | Lista propia |
| RC-04 | `limit` fuera de 1–20 | I | 400 |
| RC-05 | Después de dejar la campaña ya no aparece en las recientes | I | Lista vacía |
| RC-06 | Abrir no cambia `campaigns.updated_at` y vale con campañas archivadas | I | 204; `updated_at` igual |
| EN-01 | Combate de la campaña (`/api/campaigns/{id}/encounter`, V54): el director lo guarda y lo recupera con ronda, orden, turno, PG negativos, derribado y tipo; sin combate da 204 | I | 200 / 204 |
| EN-02 | Jugador, OTHER y ANON no lo leen, no lo guardan ni lo borran; la respuesta no filtra nombres; id inexistente | I | 403 / 401 / 404 |
| EN-03 | Un dispositivo con una versión vieja (o que cree que no había combate) no pisa los cambios de otro | I | 409; queda lo guardado |
| EN-04 | "Empezar de cero" lo borra; una versión anterior no lo resucita; hay un solo combate por campaña | I | 204 / 409; 1 fila |
| EN-05 | Campaña archivada: se lee, pero no se guarda ni se borra | I | 200 / 409 |
| EN-06 | Validaciones: nombre vacío, ronda 0, iniciativa fuera de rango, tipo inválido, dos con el turno, más de 100 combatientes, personaje de otra campaña | I | 400; no se guarda nada |
| EN-07 | Un personaje de la campaña queda vinculado por `characterId` | I | 200 |
| EN-08 | Etapa 5: dos guardados simultáneos con la misma versión (lectura con `SELECT … FOR UPDATE`) | I | Uno 200 y el otro 409; versión +1, sin mezclar combatientes |
| CS-01 | Ficha (V55): los datos nuevos se guardan y se leen desde la campaña; un jugador crea su propio PJ (y un segundo); otro jugador no lo edita; nivel fuera de rango | I | 200 / 404 / 400 |
| CS-02 | Los PNJ entran ocultos: no aparecen en la lista del jugador y su ficha y sus notas dan 404; solo el director cambia la visibilidad | I | 404 / 403 / 204 |
| CS-03 | Atributos: validación y normalización por tipo; un jugador no crea secretos ni toca atributos ajenos; los secretos no llegan al jugador (ni en el JSON) ni a otra campaña, donde sí aparecen los públicos | I | 201 / 400 / 403 / 404 |
| CS-04 | Notas: cada una de las cinco visibilidades la lee exactamente quien corresponde (director, jugador del PJ y otro jugador) | I | Listas exactas por rol |
| CS-05 | Notas: visibilidades prohibidas por rol, `PLAYER_DM` en un PNJ, título vacío; solo el autor edita; el director borra las que lee y no ve las demás; un ajeno no entra | I | 400 / 403 / 404 / 204 |
| CS-06 | Campaña archivada: la ficha y las notas se leen (`readOnly`), pero no se escriben notas, atributos ni visibilidad | I | 200 / 409 |
| CS-07 | Baja de cuenta: las notas personales se borran y las demás quedan sin autor | I | 0 filas; autor nulo |
| CS-08 | Un jugador no suma un PNJ a la campaña ni reasigna su PJ (o lo vuelve PNJ); el director sí lo reasigna | I | 403 / 200 |
| CS-U1 | `normalizeValue`: números (con coma decimal), sí/no y texto; rechaza valores que no coinciden con el tipo | U | Valor normalizado / 400 |
| DE-01..02 | Motor de dados (Etapa 4): el parser acepta las formas válidas (espacios, `d20`, `d%`, `kh`/`kl`, signo inicial) y arma los términos | U | Forma normalizada |
| DE-03 | El parser rechaza lo que no es su gramática: `1d20;DROP TABLE users`, `Math.random()`, `2**3`, `${jndi:…}`, `<script>`, dígitos no ASCII, saltos de línea, `*`, `/`, paréntesis, `!`, `r` | U | `DiceFormulaException` |
| DE-04 | Topes: dados por término y en total, caras, `kh`/`kl`, constantes, largo, términos y números enormes | U | El código de error de cada tope |
| DE-05..07 | Tirador: suma y desglose con modificadores con nombre, `kh`/`kl` con empates, términos negativos, valores en rango, todas las caras y determinismo con semilla | U | Totales exactos |
| DE-08 | Topes de los modificadores (valor y cantidad) | U | `DiceFormulaException` |
| DR-01 | `POST /api/dice/roll` sin sesión: calcula y no guarda; el historial general pide sesión | I | 200 con `id` null; 401 |
| DR-02 | Fórmulas y modificadores inválidos desde la API | I | 400 con mensaje y posición |
| DR-03 | El historial general es de cada usuario; `limit`; vaciarlo no toca el de otro | I | Lista propia; 400 con `limit=51`; 204 |
| DR-04 | Una tirada pública con el PJ propio la ve toda la mesa, con autor | I | 200 |
| DR-05 | **Secretas:** el jugador no las recibe en la lista ni por id; `filter=secret` le está prohibido; el JSON crudo no tiene la etiqueta, la fórmula ni `SECRET`. El director las ve | I | 404 / 403; ausentes |
| DR-06 | Un jugador no tira `SECRET`, ni `PERSONAL` en campaña, ni con el PJ de otro, ni con un PNJ, ni grupales; el director tira con cualquiera | I | 403 / 400 |
| DR-07 | Grupal: fórmula + atributo (sin distinguir mayúsculas) + modificadores para todos y por objetivo; `attributeMissing`; nombres libres; sin objetivos | I | Fórmulas y totales exactos; 400 |
| DR-08 | Un atributo `dmOnly` solo se usa en una tirada secreta | I | Pública sin el valor |
| DR-09 | Un PNJ oculto sale anónimo para los jugadores (también en el JSON crudo) y con nombre cuando el director lo muestra | I | `hiddenCharacter: true` |
| DR-10 | `inCombat` guarda la ronda del combate de la campaña, si hay uno | I | `encounterRound` |
| DR-11 | Paginación con `before`; OTHER 403, ANON 401, campaña archivada 409 (el historial se sigue leyendo) | I | Según el caso |
| DR-12 | Límite de tiradas por IP y su ventana de un minuto | U | 429 al pasarse; libre después |
| DR-13 | Baja de cuenta: se borran las tiradas generales y las de campaña quedan sin autor | I | 0 filas; `authorId` nulo |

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
| ER-06 | Etapa 5: `Content-Type` no soportado y `Accept` imposible | I | 415 con mensaje / 406 |
| ER-07 | Subidas (campaña, avatar, personaje) con JSON en lugar de multipart, o multipart sin el campo `file` | I | 415 / 400, nunca 500 |
| ER-08 | `/xp-logs?sort=` por una propiedad inexistente | I | 400 |
| ER-09 | Un CHECK violado (MySQL 3819) que llega al manejador; otro error de datos | U | 400 / 500 genérico |

### 2.7 Base de datos

| ID | Caso | Tipo | Esperado |
|---|---|:-:|---|
| DB-01 | Instalación limpia: todas las migraciones (hoy V1–V57) sobre una base vacía y `validate` OK | I | ✅ **Pasa** (`GoblinMasterApplicationIT`) |
| DB-02 | Restricciones: un solo OWNER por campaña, `user_code` único, nivel de conjuro entre 0 y 9 | I | La base rechaza el dato |
| DB-03 | Borrar un conjuro o una dote borra en cascada sus traducciones y niveles | I | Sí |
| DB-04 | Restricciones de V51 insertando por JDBC, sin pasar por la API: iniciativa base fuera de -100..100, XP de sesión mayor a 10.000.000, `token_version` negativo | I | La base rechaza el dato (error 3819 de MySQL) |
| MG-01 | Etapa 5: actualizar una base **con datos** de V52 (antes de la reforma) a la última versión: usuarios (uno ADMIN), campaña activa y archivada, PJ y PNJ (uno dado de baja), XP con participante, conjuro, dote y regla caseros habilitados | I | Todas las filas y columnas previas quedan idénticas |
| MG-02 | Las columnas y tablas nuevas arrancan sin cambiar el comportamiento: vínculos visibles para los jugadores, `last_opened_at` y la ficha en NULL, tablas nuevas vacías | I | Sí |
| MG-03 | El esquema actualizado es igual al de una base creada desde cero: columnas, tipos, nulabilidad, valores por defecto, índices, FK con su regla de borrado y CHECK | I | Idéntico (`information_schema`) |
| MG-04 | V62 con una URL de Cloudinary sin migrar: Flyway falla por `chk_v62_todo_migrado`, la columna sigue con su URL y no se copia nada a `image_migrations` | I | Falla sin borrar nada |

### 2.7.1 Matriz de permisos (Etapa 5 de la reforma, punto 5.4)

Todo se comprueba contra la API, en `security/PermissionMatrixIT`.

| ID | Caso | Tipo | Esperado |
|---|---|:-:|---|
| PM-01 | Un jugador no recibe las notas `DM_PRIVATE` ni las `PLAYER_DM` de otro jugador (ni en el JSON crudo), y no edita ni borra notas ajenas | I | Ausentes; 403/404 |
| PM-02 | Un jugador no consulta tiradas secretas: lista, por id, `filter=secret`, `filter=mine` | I | Ausentes / 404 / 403 / vacía |
| PM-03 | Un jugador no lee, edita, da de baja, cambia la imagen ni toca atributos o visibilidad de un PJ ajeno o de un PNJ (aunque esté visible) | I | 404 / 403 |
| PM-04 | Un usuario ajeno recibe 403 o 404 en **33** endpoints de la campaña (campaña, miembros, código, transferencia, personajes, ficha, atributos, notas, combate, XP, contenido casero, tiradas, vincular personaje); nada cambia | I | 403/404 en todos |
| PM-05 | Director de A sobre la campaña B: 403. Edita un PJ de su campaña activa, no lo da de baja entero; con la campaña archivada lo lee pero no lo edita. El jugador sí lo da de baja | I | 403 / 200 / 403 / 404 / 409 / 204 |
| PM-06 | Un ADMIN no entra a campañas de las que no es miembro (no hay acceso administrativo a campañas) | I | 403 |
| PM-07 | Parámetros de URL: nota, atributo secreto y tirada de A pedidos con la ruta de B; personaje que no está en la campaña; tiradas con un `characterId` de otra campaña; ids inventados | I | 404 / 400 |
| PM-08 | El código de invitación solo le llega al director (`/{id}`, `/`, `/my`, `/recent` y la respuesta de `join`); una campaña archivada no se transfiere | I | Ausente para el jugador; 409 |
| PM-09 | Endpoints sin cobertura previa: lista de personajes, `GET`/`DELETE /api/characters/{id}`, `/campaigns/my`, `xp-logs/by-participant`, alta y baja de conjuros y dotes caseros en la campaña (solo el director) | I | 200 / 204 / 403 |

### 2.7.2 Tesorería (V58)

El diseño está en [`arquitectura.md`](arquitectura.md), sección 4.

**Lógica monetaria** (`treasury/money`, unitarios):

| ID | Caso | Tipo | Esperado |
|---|---|---|---|
| TM-01..04 | Los decimales bajan a las monedas menores (175,5 PO = 175 PO y 5 PP; 2,75 PT = 2 PT, 7 PO y 5 PP); los enteros nunca suben (15 PP siguen siendo 15 PP); mezcla de denominaciones; ceros a la derecha | U | Monedas exactas |
| TM-05..08 | Decimales de más (1,55 PP), formatos inválidos (signo, exponente, dígitos no ASCII), cero y topes (10¹⁵ PC por operación) | U | `MoneyException` con su código; nunca redondea |
| TM-10..15 | Pago con las monedas pedidas, con monedas menores antes que romper una mayor, vuelto en cascada, montos mixtos, fondos justos e insuficientes, cantidades grandes | U | Saldo exacto |
| TM-16 | Propiedad sobre 20.000 pagos al azar: conserva el valor, nunca deja negativos y es determinista | U | Siempre |
| TM-20..25 | Cambio de monedas: todo el oro a cobre, todo el cobre a platino con resto, cantidades parciales, errores, tope del monedero y propiedad sobre 10.000 cambios | U | Valor intacto |

**Operaciones** (`TreasuryIT`):

| ID | Caso | Tipo | Esperado |
|---|---|---|---|
| TR-01 | Los monederos de personaje se crean al abrir la tesorería, una sola vez; uno nuevo aparece al volver a abrirla | I | Uno por personaje |
| TR-02..03 | Ingreso con decimales; retiro sin la moneda pedida (con vuelto) | I | 201 y saldo exacto |
| TR-04 | Fondos insuficientes | I | 409; saldo y movimientos sin cambios |
| TR-05 | Transferencias entre personajes y con fondos; a sí mismo | I | Total conservado; 400 |
| TR-06 | **Atomicidad:** el destino no puede recibir (tope) o el origen no puede pagar | I | Ningún saldo cambia y no queda ningún movimiento |
| TR-07 | Cambio de monedas en los dos sentidos, con resto y con cantidad parcial | I | 201; 400 si no alcanza para una moneda |
| TR-08 | Ajustes del director (ingreso y egreso) | I | 201; 400 con los dos monederos |
| TR-09 | **Correcciones:** compensan por valor y el original queda marcado; no se corrige dos veces, ni una corrección, ni un cambio, ni si el dinero ya se gastó | I | 201; 409 |
| TR-10 | **Idempotencia:** la misma clave y el mismo pedido devuelven el original; con otro pedido, 409; sin clave o inválida, 400; la clave es por usuario | I | 200 con el mismo id; una sola fila |
| TR-11 | Vista previa: calcula sin guardar, con los mismos errores | I | Sin filas nuevas |
| TR-12 | Historial: filtros por tipo, monedero, personaje y fechas; paginación con `before`; `limit`, rango y tipo inválidos | I | Según el caso; 400 |
| TR-13 | **Inmutabilidad:** no hay `PUT`/`PATCH`/`DELETE` de movimientos; el repositorio no tiene métodos de edición; las entidades son `@Immutable`; la suma de los asientos es el saldo | I | 404/405; fila intacta |
| TR-14 | Fondos compartidos: alta, edición, archivo (congelado) y restauración; un monedero de personaje no se archiva | I | 201 / 200 / 409 / 400 |

**Permisos** (`TreasuryPermissionIT`):

| ID | Caso | Tipo | Esperado |
|---|---|---|---|
| TP-01 | Un saldo privado: otro jugador ve el personaje sin saldo y sin historial; el dueño y el director, todo | I | `balance` null; 404 |
| TP-02 | El jugador pone su saldo en `PARTY`: el resto lo ve, pero no su historial ni puede operarlo; nadie más cambia su visibilidad | I | 200; 404; 403 |
| TP-03 | Un PNJ oculto no aparece; en el historial sale anónimo (sin id ni nombre); no se le manda dinero; aparece al mostrarlo | I | 404; `hidden: true` |
| TP-04 | El jugador solo ingresa, retira y cambia en sus monederos; ajustes y correcciones son del director | I | 403 / 404 |
| TP-05 | Transferencias entre personajes: apagadas por defecto, las configura el director; nunca desde un monedero ajeno | I | 403 → 201 |
| TP-06 | Fondos: los privados no existen para el jugador; depósitos y retiros según los permisos del fondo; su historial lo ve la mesa; crearlos es del director | I | 404 / 403 / 201 |
| TP-07 | Campaña archivada: operaciones, visibilidad, configuración y fondos de solo lectura; el historial se lee | I | 409; 200 |
| TP-08 | Monederos de otra campaña | I | 404; saldos intactos |
| TP-09 | Anónimo, no miembro y campaña inexistente; un extraño no crea monederos | I | 401 / 403 / 404 |
| TP-10 | Un personaje quitado de la campaña congela su monedero; al volver, recupera el mismo | I | 409; mismo id y saldo |
| TP-11 | Los flags de acciones del resumen siguen el rol | I | Según el caso |
| TP-12 | Los mensajes siguen el idioma pedido (`gp` en inglés) | I | Texto en inglés |

**Concurrencia** (`TreasuryConcurrencyIT`, 16 hilos):

| ID | Caso | Tipo | Esperado |
|---|---|---|---|
| TC-01 | 200 retiros de 1 PO a la vez contra 100 PO | I | Exactamente 100 dan 201 y 100 dan 409; saldo 0 |
| TC-02 | 100 transferencias cruzadas A↔B a la vez | I | Todas 201, sin deadlocks; total intacto |
| TC-03 | La misma `Idempotency-Key` enviada 10 veces a la vez | I | Un solo movimiento |

`AccountDeletionIT` suma un caso: los movimientos de quien se da de baja se conservan con el autor anónimo, y su PJ (ahora PNJ) lo administra el director. `MigrationUpgradeIT` comprueba que las tablas de V58 quedan vacías después de migrar.

**Robos del director** (`TreasuryTheftIT`, V59):

| ID | Caso | Tipo | Esperado |
|---|---|---|---|
| TT-01 | Robo sin tirada | I | Baja el saldo; el jugador no ve el movimiento (ni filtrando por su monedero); el director lo ve con `concealed` |
| TT-02 | Robo hacia el monedero de un PNJ, pagando con vuelto | I | El ladrón recibe las monedas; los dos libros cuadran |
| TT-03 | Robo sin destino | I | El dinero desaparece; el libro cuadra |
| TT-04 | Percepción ≥ CD | I | No queda oculto; el jugador lo ve como `THEFT`, sin los datos de la tirada y con el ladrón oculto anónimo |
| TT-05 | Percepción < CD, y vista previa | I | Queda oculto; la vista previa devuelve `noticed` sin guardar nada |
| TT-06 | Revelar | I | El jugador ve el robo y su corrección; revelar de nuevo da 200 sin duplicar; un movimiento común da 409 |
| TT-07 | Corregir un robo | I | Si estaba oculto, la corrección nace oculta; si el jugador lo vio, no |
| TT-08 | Un jugador roba o revela | I | 403 |
| TT-09 | Sin fondos o con la campaña archivada | I | 409, sin cambios |
| TT-10 | Idempotencia y validación | I | La misma clave con otra tirada da 409; tirada en otro tipo, fuera de rango o con origen igual al destino dan 400 |
| TT-11 | CHECK de V59 | I | La base rechaza un ingreso oculto, un robo sin "se dio cuenta", una tirada a medias y un robo notado pero oculto |

**Tiempo real** (`TreasuryStreamIT`, Etapa D). Para comprobar que alguien *no* recibió algo, después se manda un evento que todos ven (la configuración) y se mira lo que llegó antes:

| ID | Caso | Tipo | Esperado |
|---|---|---|---|
| TS-01 | Conexión al stream | I | Sin sesión, 401; quien no es miembro, 403 o 404; el miembro recibe `ready` con `retry`, `no-transform` y `X-Accel-Buffering: no` |
| TS-02 | Un ingreso al PJ de un jugador | I | Le llega al dueño y al director con el id; a otro jugador que no ve el saldo, nada |
| TS-03 | Robo oculto y revelación | I | La jugadora recibe su monedero sin el id ni el PNJ; el director, todo; al revelar, `reveal` con el id |
| TS-04 | Movimiento entre monederos que el jugador no ve | I | No le llega |
| TS-05 | Operación rechazada o repetida | I | No avisa |
| TS-06 | Archivar un fondo y mostrar un PNJ | I | Avisan con `wallet` |
| TS-07 | Quien deja la campaña | I | Se cierra su conexión y no recibe más |
| TS-08 | 7 conexiones del mismo usuario | I | Quedan 5; las más viejas se cierran |
| TS-09 | Corrección de un robo oculto | I | Tampoco manda el id |
| TS-10 | Movimiento en un fondo del grupo | I | Le llega a todos con el id |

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

### 2.10 Servicio de imágenes (`image-service`, Vitest)

Se corren desde `image-service/` con `npm test` (`npm run test:coverage` para la cobertura). No necesitan Docker: los archivos de prueba se generan con sharp en cada corrida y cada test usa una carpeta temporal propia. **Tipo:** V = Vitest (con `app.inject`, sin abrir un puerto) · M = manual.

| ID | Caso | Tipo | Esperado |
|---|---|:-:|---|
| IV-01 | JPEG, PNG y WebP válidos; detecta transparencia | V | Aceptados con su formato y dimensiones |
| IV-02 | SVG (con y sin `<?xml`), HTML, PDF, ZIP, ejecutables (MZ, ELF), GIF y WebP animado, **por contenido**: la extensión y el MIME del cliente no cuentan. El SVG ni llega a sharp | V | `unsupported_format` (415) |
| IV-03 | Vacío, firma de JPEG seguida de basura, solo la firma | V | `file_empty` (400) / `corrupt_image` (422) |
| IV-04 | Más bytes que el límite; menos de 16 px; bomba de descompresión (IHDR de 20 000 × 20 000 en menos de 1 KB); 7000 × 7000 (49 MP > 40); proporción 40:1; el rechazo por cabecera tarda menos de 500 ms | V | `file_too_large` (413) / `invalid_dimensions` (422) |
| IP-01 | Variantes: 4000 × 2000 → 300 × 150, 1200 × 600, 1920 × 960; vertical 1000 × 3000 → 100 × 300, 400 × 1200, 640 × 1920 (Etapa 5: la caja de large es de 1920 × 1920); una de 120 × 80 no se agranda; todo WebP; reduce el tamaño | V | Sí |
| IP-02 | Transparencia: el hueco queda con alfa 0 y el resto semitransparente; una imagen sin alfa no gana canal | V | Sí |
| IP-03 | EXIF, GPS, XMP e ICC eliminados (el texto de la cámara no queda en el archivo); la orientación EXIF se aplica antes | V | Sí |
| IP-04 | PNG cortado y cabecera que promete más píxeles que `limitInputPixels` | V | `corrupt_image`, sin tirar el proceso |
| IP-06 | `large` nunca queda más chica que `standard`: retratos, cuadradas y apaisadas (Etapa 5) | V | Sí |
| IP-07 | Si la imagen entra en la caja de `standard`, `large` reutiliza `standard` (`sameAs`) en vez de codificarse de nuevo | V | Sí |
| IP-08 | Con calidades distintas en `standard` y `large`, no se reutiliza | V | Sí |
| IU-01 | URL firmada: vigente, con la clave anterior (rotación); vencida, más lejana que el máximo, de otra imagen o categoría, `exp` alterado, firma alterada, `kid` desconocido, parámetros faltantes o mal formados | V | Solo las dos primeras pasan |
| IU-02 | Token de servicio: actual y anterior; ausente, otro, `Basic`, espacios extra, minúsculas | V | Solo los dos primeros pasan |
| IC-01 | Configuración: valores por defecto; no arranca sin token, con token o secreto corto, sin `kid`, `kid` repetido, números inválidos o fuera de rango | V | `ConfigError` |
| IL-01 | Límite de trabajos: con los lugares ocupados y la cola llena, `busy` (503); un trabajo que falla libera su lugar | V | Sí |
| IA-01 | Subida: 201 con variantes y métricas, sin el hash; en disco solo `{id}/{thumb,standard,large}.webp` + `meta.json`, `.tmp` vacío; idempotente (200, misma imagen); otro archivo con el mismo id 409 sin pisar; guarda la visibilidad | V | Sí |
| IA-02 | Rechazos por la API (SVG, SVG/HTML/ejecutable renombrados, PDF, GIF, corrupto, cortado, bomba, vacío, `image/png` del cliente, JSON, más de 5 MB) sin dejar nada guardado; id no UUID, en mayúsculas, categoría desconocida y *path traversal* | V | 415 / 422 / 400 / 413; 400 o 404, nada escrito afuera |
| IA-03 | Rutas internas sin token, con token incorrecto o en la query: 401 en las cinco; el token anterior sirve; sin token no se borra | V | Sí |
| IA-04 | Entrega: pública 200 WebP con `nosniff`, CSP `sandbox`, caché pública y `noindex`; cada variante su tamaño; HEAD; ETag → 304; privada sin firma 404; con firma 200 y caché privada, para cualquier variante y con la clave anterior; firma vencida, de otra imagen, de otra clave, demasiado larga o de otra categoría 404; id/variante/categoría inválidos o equivocados y *path traversal* 404; `/media/../internal` no saltea el token | V | Sí |
| IA-05 | Metadatos sin rutas del disco; borrar → 204, deja de servirse, segundo borrado 404; listado por fecha; OpenAPI con token | V | Sí |
| IA-06 | `/health`; ruta desconocida 404 con el formato de error | V | Sí |
| IA-09 | Variante reutilizada por la API: en disco solo `thumb` y `standard`; `storedBytes` no la cuenta dos veces; `large` entrega los mismos bytes con otro ETag | V | Sí |
| IS-01 | `init` crea las carpetas y limpia escrituras cortadas; `put` no pisa; el almacenamiento rechaza ids que no son UUID aunque se llame directo; permisos 0700/0600 (se omite en Windows) | V | Sí |
| IS-02 | Persistencia: la imagen sigue después de cerrar y volver a armar el servicio | V | Sí |
| IS-03 | Más pedidos que el límite por minuto → 429 `rate_limited`; una imagen de 6000 × 6000 (36 MP) se procesa sin tirar el servicio y la memoria no queda retenida | V | Sí |
| IS-04 | Variantes reutilizadas en el almacenamiento: `put` no escribe el archivo repetido; una imagen del formato anterior (con `large.webp`) se sigue entregando; un `sameAs` alterado en `meta.json` (otra variante con `sameAs` o un valor inválido) se ignora | V | Sí |
| IM-01 | Contenedor Docker (`--read-only`, `--cap-drop ALL`, 512 MB): healthy; subida 201 y sin token 401; corre como `node`; archivos 0600 y carpetas 0700; el código no se puede escribir; **la imagen sigue después de borrar y recrear el contenedor** (volumen) | M | Sí |

### 2.11 Imágenes en Spring (V60, `common/images`)

Spring sube al servicio de imágenes y guarda la referencia en `images`. En los IT el servicio es un cliente en memoria (`support/FakeImageServiceClient`, `@Primary` vía `ImageTestConfig`) que deja simular rechazos y caídas; el cliente HTTP real se prueba con `MockRestServiceServer` y, en GK, contra el contenedor de `image-service/` (Testcontainers construye su `Dockerfile`; la primera corrida tarda más). **Tipo:** U = unitario · I = integración · K = contrato con el servicio real.

| ID | Caso | Tipo | Esperado |
|---|---|:-:|---|
| GU-01 | Firma de Spring igual a la de Node (vector calculado con `node:crypto`) | U | Igual |
| GU-02 | Vencimiento: fin de la ventana de 12 h + 12 h, igual para toda la ventana | U | Entre 12 y 24 h |
| GU-03 | Query `exp`, `kid`, `sig` base64url de 43 caracteres | U | Sí |
| GU-04..07 | URL de la respuesta: pública sin firma; personaje firmada; sin imagen, `null` (desde V62; antes, la de Cloudinary); PENDING o DELETE_PENDING no se muestran | U | Sí |
| GU-08..10 | Validación en Spring: JPEG/PNG/WebP por firma sin mirar el Content-Type; vacío, más de 5 MB, SVG, GIF y texto rechazados | U | 400 |
| GU-11..12 | Configuración: valores por defecto, varias claves; secretos cortos, `kid` faltante o repetido, URL no http no arrancan; `toString` sin secretos | U | Sí |
| GU-13..21 | Cliente HTTP: subida válida con la visibilidad de la categoría; 400/413/415/422 traducidos sin reintento; 5xx y errores de red se reintentan; un reintento que funciona devuelve el resultado; `timeout` de procesamiento sin reintento; respuestas con otro id, otro formato o sin variantes rechazadas; borrar (204/404), consultar y listar; servicio que no responde corta por timeout | U | Sí |
| GI-01 | Avatar: fila ACTIVE y PUBLIC, FK puesta, archivo en el servicio, misma URL en `/auth/me` y `/api/users/me` | I | Sí |
| GI-02 | Reemplazo: la anterior pasa a DELETED con fecha y se borra del servicio | I | Sí |
| GI-03 | Portada: un jugador 403 sin dejar filas; el director sí; el jugador ve la URL; campaña archivada 409 sin dejar filas | I | Sí |
| GI-04 | Personaje: un ajeno 4xx sin dejar filas; URL firmada (`kid`, `sig`) en la ficha, el listado de la campaña y `/api/characters/{id}` | I | Sí |
| GI-05 | PNJ oculto: su UUID no aparece en lo que recibe el jugador; al mostrarlo, sí con firma | I | Sí |
| GI-06 | Rechazo del servicio: 400 con el mensaje traducido, fila DELETED; un SVG lo frena Spring sin crear fila | I | Sí |
| GI-07 | Servicio caído: 503, fila PENDING, la entidad no cambia; el barrido la descarta pasada 1 h | I | Sí |
| GI-08 | Sin imagen, `imageUrl` vacío; al subir una, la nueva; las columnas de Cloudinary ya no existen (V62) | I | Sí |
| GI-09 | Baja de cuenta: el avatar se desvincula, queda DELETED y se borra del servicio | I | Sí |
| GI-10 | Borrado que falla: DELETE_PENDING con un intento registrado; el barrido lo completa | I | Sí |
| GI-11 | Huérfanas: con el barrido de huérfanas apagado no se borra nada; prendido, solo lo viejo que la base no conoce (no lo que está en uso ni lo reciente) | I | Sí |
| GI-12 | La transacción del dominio falla: la imagen nueva queda DELETED, sin metadatos y fuera del servicio | I | Sí |
| GI-13 | CHECK de V60 (ACTIVE sin dimensiones, DELETED sin fecha, UUID inválido), UNIQUE de la FK y FK sin borrado | I | Rechazados |
| GI-14 | `--check-images` (Etapa 5): informa las imágenes activas que faltan en el servicio, sin cambiar nada; sin la opción, no hace nada | I | Sí |
| GK-01 | Servicio real: sube un PNG de 2400 × 1600 (guarda 1920 × 1280, la variante large), repetir es idempotente, consultar; la pública se sirve en WebP | K | Sí |
| GK-02 | SVG con `<script>` → `unsupported_format`; 10 × 10 → `invalid_dimensions` | K | Rechazados |
| GK-03 | La URL firmada que arma Spring la acepta el servicio (también otra variante); sin firma, alterada o usada con otro personaje, 404 | K | Sí |
| GK-04 | Listar, borrar (true, después false), consultar vacío, `/media` 404 | K | Sí |
| GK-05 | Otro token: el servicio no atiende | K | Error de configuración |
| ~~GK-06~~ | (retirado en V62) Verificación del migrador por `/media`: la pública se entrega en WebP sin firma; la privada, solo con la firma de Spring; una que no existe, vacío | K | Sí |

### 2.12 Migración desde Cloudinary (V61, `common/images/migration`)

> **Retirado en la Etapa 6 (V62):** el migrador, sus pruebas (MU-01..12, MI-01..13) y GK-06 se borraron junto con las columnas de Cloudinary. La tabla queda como registro de lo que se probó.

El comando `--migrate-images` copia las imágenes de Cloudinary al servicio propio y deja registro en `image_migrations`. En los IT, Cloudinary es `support/FakeLegacyDownloader` (respuestas por URL, `@Primary`) y el servicio de imágenes el cliente en memoria; la base, las transacciones y los bloqueos son reales. El descargador HTTP real se prueba contra un servidor HTTP local. **Tipo:** U = unitario · I = integración.

| ID | Caso | Tipo | Esperado |
|---|---|:-:|---|
| MU-01 | Política de URL: acepta `https://res.cloudinary.com/{cuenta}/image/upload/…` (también con `:443` y transformaciones) | U | Sí |
| MU-02 | Rechaza (SSRF): http, otra cuenta, video, `image/fetch` remoto, hosts parecidos, usuario en la URL, mayúsculas, otro puerto, IP, `localhost`, `[::1]`, metadatos de la nube, `file:`, `ftp:`, `..`, `//`, `%2e`, query, fragmento, rutas relativas y texto (24 casos) | U | Rechazadas |
| MU-03 | Sin cuenta configurada (o con un nombre inválido) no se descarga nada; URL de más de 500 caracteres | U | Rechazadas |
| MU-04 | Descarga un archivo | U | Sí |
| MU-05 | 404 sin reintento; 503 reintentable; 403 sin reintento | U | Sí |
| MU-06 | No sigue redirecciones (el destino no recibe el pedido) | U | `redirect` |
| MU-07 | Más de 10 MB: con `Content-Length` y sin él (se corta sin cargarlo entero) | U | `too_large` |
| MU-08 | Archivo vacío | U | `empty` |
| MU-09 | Servidor que no responde: corta por tiempo | U | `timeout` |
| MU-10 | Puerto cerrado | U | `connection`, reintentable |
| MU-11 | Reducción medida: positiva, negativa y con tope | U | Sí |
| MU-12 | El comando solo corre con `--migrate-images`; lee `--retry-failed`, `--dry-run`, límite y concurrencia (con tope 8); un número inválido falla | U | Sí |
| MI-01 | Éxito: fila COMPLETED con bytes y reducción, imagen ACTIVE de origen `CLOUDINARY_MIGRATION` con el dueño de la campaña, FK puesta, la API da `/media`, la URL vieja sigue en su columna; otra corrida no duplica ni vuelve a descargar | I | Sí |
| MI-02 | Avatar y personaje; la del personaje se verifica con firma (el falso no entrega una privada sin firma) y la API la da firmada | I | Sí |
| MI-03 | URL no permitida (otro host, http, otra cuenta, IP de metadatos): FAILED `url_not_allowed`, sin descargar ni crear imágenes; la API sigue dando la URL vieja | I | Sí |
| MI-04 | 404: FAILED `not_found` con un solo intento, sin imágenes | I | Sí |
| MI-05 | SVG descargado: lo frena Spring sin llegar al servicio; JPEG dañado: lo rechaza el servicio, la imagen queda DELETED y fuera del servicio | I | FAILED |
| MI-06 | Error de conexión: se reintenta (2 fallas y éxito → COMPLETED en 3 intentos); si sigue, FAILED después de 3 | I | Sí |
| MI-07 | `/media` caído: FAILED sin asignar; una corrida sin `--retry-failed` no la toca; con él, se completa y la imagen del intento anterior queda DELETED y fuera del servicio | I | Sí |
| MI-08 | El usuario subió otra portada (o quitó la URL) después del inventario: SUPERSEDED, sin descargar, gana la del usuario | I | Sí |
| MI-09 | Dos entidades con la misma URL: cada una con su imagen | I | Sí |
| MI-10 | Corte a mitad de camino (fila STORED con una imagen PENDING en el servicio): la corrida siguiente la completa y descarta la del corte | I | Sí |
| MI-11 | `--dry-run`: inventaria y no descarga | I | Sí |
| MI-12 | Deshacer: con la FK en NULL la API vuelve a dar la URL de Cloudinary | I | Sí |
| MI-13 | CHECK de V61 (tabla de origen, STORED sin imagen, COMPLETED sin datos, intentos negativos) y UNIQUE del inventario | I | Rechazados |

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
| 2026-12-05 (Fase 9, final) | `./mvnw verify` | ✅ **37 unitarios + 77 de integración, 0 fallos**; combinado 80,6 % de líneas y 63,9 % de ramas. |
| 2026-12-08 (Reforma, Etapa 1) | `./mvnw verify` | ✅ **37 unitarios + 84 de integración, 0 fallos** (`CampaignRecentIT` RC-01..06 y PF-02 de recientes; V53 sobre la base vacía); combinado 80,7 % de líneas y 64,2 % de ramas |
| 2026-12-08 (Reforma, Etapa 1) | V53 sobre la base de desarrollo (`goblinmaster`, con datos) | ✅ Migró en 0,12 s; Hibernate validó el esquema; smoke con curl de `/opened` (204), `/recent` (lista con `lastOpenedAt`), `limit=0` (400) y anónimo (401) |
| 2026-12-08 (Reforma, Etapa 2) | `./mvnw verify` | ✅ **37 unitarios + 91 de integración, 0 fallos** (`EncounterIT` EN-01..07; V54 sobre la base vacía); combinado 81,5 % de líneas y 64,8 % de ramas |
| 2026-12-08 (Reforma, Etapa 3) | `./mvnw verify` | ✅ **39 unitarios + 99 de integración, 0 fallos** (`CharacterSheetIT` CS-01..08, `AttributeValueTest` CS-U1; V55 sobre la base vacía); combinado 83,0 % de líneas y 69,1 % de ramas |
| 2026-12-08 (Reforma, Etapa 3) | V55 sobre la base de desarrollo (`goblinmaster`, con datos) | ✅ Esquema en versión 55 y validado por Hibernate; ficha, atributos y notas probados desde el navegador |
| 2026-12-08 (Reforma, Etapa 4) | `./mvnw verify` | ✅ **104 casos unitarios (49 métodos; cada caso parametrizado cuenta) + 111 de integración, 0 fallos** (`DiceFormulaParserTest`, `DiceRollerTest`, `DiceRateLimiterTest`, `DiceRollIT` DR-01..13; V56 sobre la base vacía); combinado 85,0 % de líneas y 74,3 % de ramas |
| 2026-12-08 (Reforma, Etapa 4) | V56 sobre la base de desarrollo (`goblinmaster`, con datos) | ✅ Esquema en versión 56 y validado por Hibernate al arrancar |
| 2026-12-08 (Reforma, Etapa 5) | `./mvnw verify` | ✅ **105 casos unitarios + 125 de integración, 0 fallos** (`PermissionMatrixIT` PM-01..09, `ErrorHandlingIT` ER-06..08, `GlobalExceptionHandlerTest` ER-09, `MigrationUpgradeIT` MG-01..03, EN-08; V57 sobre la base vacía); combinado 87,7 % de líneas y 75,7 % de ramas |
| 2026-12-08 (Reforma, Etapa 5) | V57 sobre `goblinmaster` y `gm_test`, y MySQL 8.4.13 temporal | ✅ Conteos iguales antes y después en desarrollo; `gm_test` sin pérdidas; 8.4: 55 migraciones, validación y smoke. Huérfanos: 0 en 9 chequeos. |
| 2026-12-08 (Reforma, Etapa 2) | V54 sobre la base de desarrollo (`goblinmaster`, con datos) | ✅ Esquema en versión 54 y validado por Hibernate; probado desde el navegador: guardar, leer desde otro navegador, "Empezar de cero" y 409 con una versión vieja |
| 2026-12-12 (Imágenes, Etapa 1) | `image-service`: `npm run lint`, `typecheck`, `test:coverage`, `build`; `docker build` | ✅ **119 tests de Vitest, 0 fallos, 1 omitido** (permisos POSIX en Windows); cobertura 93,0 % de líneas y 81,5 % de ramas. IM-01 manual en Docker: persistencia al recrear el contenedor |
| 2026-12-12 (Imágenes, Etapa 2) | `./mvnw verify` | ✅ **157 unitarios + 194 de integración, 0 fallos** (GU-01..21, GI-01..13, GK-01..05; V60 sobre la base vacía y desde V52 con datos) |
| 2026-12-12 (Imágenes, Etapa 4) | `./mvnw verify` | ✅ **193 unitarios + 208 de integración, 0 fallos** (MU-01..12, MI-01..13, GK-06; V61 sobre la base vacía y desde V52 con datos) |
| 2026-12-12 (Imágenes, Etapa 4) | V61 en una base descartable, en `goblinmaster` (con backup) y en `gm_test` (E2E: 59 + 1 omitido); `--migrate-images` real | ✅ Esquema en versión 61 y validado por Hibernate. Inventario: 1 URL; migrada (COMPLETED, 0 FAILED); las tres variantes responden por `/media` |
| 2026-12-12 (Imágenes, Etapa 5) | `./mvnw verify` | ✅ **193 unitarios + 209 de integración, 0 fallos** (GI-14 nuevo; GK-01 con la caja de large de 1920 × 1920, contra la imagen Docker reconstruida) |
| 2026-12-12 (Imágenes, Etapa 5) | `image-service`: `lint` / `typecheck` / `test:coverage` / `build` | ✅ **123 pasan + 1 omitida** (IP-06..08, IA-09, IS-04); 93,2 % de líneas y 82,7 % de ramas |
| 2026-12-12 (Imágenes, Etapa 5) | Compose de producción `gm_prodtest` con el servicio de imágenes, `backup.sh`, `restore.sh` y `--check-images` | ✅ Ver `despliegue.md` 12.1 |
| 2026-12-12 (Imágenes, Etapa 6) | V62 en una copia de `goblinmaster` (pasa) y en otra con una URL de Cloudinary sin migrar (la guarda la frena sin borrar nada); después en `goblinmaster` (con backup) y en `gm_test` (E2E) | ✅ |
| 2026-12-12 (Imágenes, Etapa 6) | `./mvnw verify` | ✅ **151 unitarios + 196 de integración, 0 fallos**, sin Cloudinary ni el migrador (salen MU-01..12, MI-01..13 y GK-06; entra MG-04) |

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
| `CampaignRecentIT` | I | 6 | RC-01..06 (Etapa 1 de la reforma) |
| `EncounterIT` | I | 8 | EN-01..08 (Etapas 2 y 5 de la reforma) |
| `CharacterSheetIT` | I | 8 | CS-01..08 (Etapa 3 de la reforma) |
| `AttributeValueTest` | U | 2 | CS-U1 (Etapa 3 de la reforma) |
| `DiceFormulaParserTest` | U | 61 | DE-01..04 (Etapa 4 de la reforma; casos parametrizados) |
| `DiceRollerTest` | U | 4 | DE-05..08 |
| `DiceRateLimiterTest` | U | 1 | DR-12 |
| `DiceRollIT` | I | 12 | DR-01..11, DR-13 |
| `PermissionMatrixIT` | I | 9 | PM-01..09 (Etapa 5 de la reforma) |
| `ErrorHandlingIT` | I | 3 | ER-06..08 |
| `GlobalExceptionHandlerTest` | U | 1 | ER-09 |
| `MigrationUpgradeIT` | I | 2 | MG-01..04 |
| `ImageUrlSignerTest`, `ImageUrlsTest`, `ImageFileValidatorTest`, `ImagesPropertiesTest` | U | 12 | GU-01..12 (imágenes propias, Etapa 2) |
| `HttpImageServiceClientTest` | U | 9 | GU-13..21 |
| `ImageUploadIT` | I | 13 | GI-01..13 |
| `ImageServiceContractIT` | K | 5 | GK-01..05 (construye la imagen Docker de `image-service/`) |
| `ImageCheckIT` | I | 1 | GI-14 (control después de restaurar, Etapa 5) |

Las cantidades son las de la Fase 8.

### 3.2 Cobertura (JaCoCo, corrida completa)

| Informe | Fase 3: líneas | Fase 3: ramas | Fase 4: líneas | Fase 4: ramas | Fase 5: líneas | Fase 5: ramas | Fase 6: líneas | Fase 6: ramas |
|---|:-:|:-:|:-:|:-:|:-:|:-:|:-:|:-:|
| Solo unitarios | 12,2 % | 14,0 % | 13,9 % | 18,2 % | 13,7 % | 18,3 % | 13,6 % | 18,1 % |
| Solo integración | 73,6 % | 53,0 % | 77,6 % | 54,2 % | 78,2 % | 54,6 % | 78,4 % | 54,8 % |
| **Combinado** | **76,3 %** | **58,1 %** | **79,6 %** | **63,4 %** | **80,3 %** | **64,0 %** | **80,5 %** | **64,2 %** |

Fase 7: solo unitarios 13,5 % de líneas y 18,1 % de ramas; solo integración 78,4 % y 54,8 %; **combinado 80,5 % y 64,1 %**.

Fase 8: solo unitarios 13,5 % de líneas y 18,0 % de ramas; solo integración 78,5 % y 54,6 %; **combinado 80,6 % y 63,9 %**.

Reforma, Etapa 2: solo unitarios 12,8 % de líneas y 17,4 % de ramas; **combinado 81,5 % y 64,8 %**.

Reforma, Etapa 3: solo unitarios 13,2 % de líneas y 15,4 % de ramas; solo integración 81,2 % y 61,8 %; **combinado 83,0 % y 69,1 %**.

Reforma, Etapa 4: solo unitarios 17,1 % de líneas y 23,4 % de ramas; solo integración 82,6 % y 64,3 %; **combinado 85,0 % y 74,3 %**. El paquete `dice`: 97,9 % y 93,6 %.

Imágenes, Etapa 4: solo unitarios 21,1 % de líneas y 25,7 % de ramas; solo integración 88,1 % y 70,2 %; **combinado 91,5 % y 79,9 %**. El paquete `common/images/migration`: 87,9 % y 77,8 %.

Imágenes, Etapa 5: solo unitarios 21,0 % de líneas y 25,6 % de ramas; solo integración 88,0 % y 70,0 %; **combinado 91,4 % y 79,7 %**.

Imágenes, Etapa 6: solo unitarios 19,8 % de líneas y 23,2 % de ramas; solo integración 90,0 % y 73,9 %; **combinado 91,8 % y 80,5 %**.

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
