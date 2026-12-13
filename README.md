<div align="center">

# 🎲 Goblin Master · API

**El backend de un asistente para directores de juego de _Pathfinder_.**
Campañas, personajes, experiencia y un compendio de conjuros, dotes y reglas, con contenido casero incluido.

<b>Español</b> · <a href="README.en.md">English</a>

<br>

![Java](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.5.16-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)
![Spring Security](https://img.shields.io/badge/Spring_Security-JWT-6DB33F?style=for-the-badge&logo=springsecurity&logoColor=white)
![MySQL](https://img.shields.io/badge/MySQL-8.0-4479A1?style=for-the-badge&logo=mysql&logoColor=white)
![Flyway](https://img.shields.io/badge/Flyway-migraciones-CC0200?style=for-the-badge&logo=flyway&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?style=for-the-badge&logo=docker&logoColor=white)
![Node.js](https://img.shields.io/badge/Node.js-imágenes_(sharp)-5FA04E?style=for-the-badge&logo=nodedotjs&logoColor=white)

</div>

---

## ✨ Qué hace

| | |
|---|---|
| 🔐 **Autenticación JWT** | Registro, login y roles globales (`USER` / `ADMIN`) |
| 🏰 **Campañas** | Dueño y jugadores, código de invitación, imagen de portada, campañas activas o archivadas |
| 🧙 **Personajes** | PJ y PNJ vinculados a una o varias campañas |
| 🎲 **Tiradas** | Motor de dados propio, tiradas generales y de campaña, grupales y secretas del director |
| 💰 **Tesorería** | Monederos por personaje y fondos compartidos, monedas físicas por denominación, historial inmutable, robos ocultos del director y tiempo real (SSE) |
| 📈 **Experiencia** | Registro de XP por sesión y por participante |
| 📖 **Compendio** | Conjuros (por clase y nivel), dotes con prerrequisitos y reglas |
| 🛠️ **Contenido casero** | Cada usuario crea sus propios conjuros, dotes y reglas, y los habilita en sus campañas |
| 🌐 **Bilingüe** | Contenido y mensajes en español e inglés, con el contenido oficial de Pathfinder ya importado |

El frontend está en el repositorio **`globinMasterFront`** (Next.js) y consume esta API.

## 🏗️ Arquitectura

```mermaid
flowchart LR
    U([👤 Usuario]) --> F[Next.js<br/>globinMasterFront]
    F -- "REST + JWT" --> A[Spring Boot API<br/>:8080]
    A -- "JPA / Hibernate" --> D[(MySQL 8.0<br/>:3307)]
    A -- "subidas (token)" --> I[image-service<br/>:3100]
    U -- "/media/..." --> I
    M[Flyway] -. "migra al arrancar" .-> D
```

- Hibernate trabaja en modo `ddl-auto=validate`: **el esquema lo define solo Flyway**, nunca Hibernate.
- El código está organizado **por funcionalidad**: cada paquete tiene su entidad, repositorio, servicio, controlador y DTOs.
- **Imágenes:** las procesa y entrega [`image-service/`](image-service/README.md), un servicio propio en Node (Fastify y sharp) que vive en este repositorio. Spring decide permisos y qué entidad tiene qué imagen; el servicio valida, genera las variantes WebP y las entrega por `/media`. Diseño y medición en [`docs/arquitectura.md`](docs/arquitectura.md#6-imágenes).

## 🚀 Puesta en marcha

> **Requisitos:** JDK 21 y Docker con Docker Compose. No hace falta instalar Maven: el repositorio incluye el wrapper (`./mvnw`, o `mvnw.cmd` en Windows). Para subir imágenes hace falta también `image-service` (Node 24): `cd image-service && cp .env.example .env && npm install && npm run dev`, con el mismo `IMAGE_SERVICE_TOKEN` y las mismas `IMAGE_URL_SIGNING_KEYS` que el `.env` del backend. Sin él la app funciona, pero las subidas dan 503.

**1. Configurá las variables de entorno**

```bash
cp .env.example .env
```

El archivo `.env` no se versiona. Spring Boot lo lee al arrancar y Docker Compose también lo usa.

**2. Levantá MySQL.** Queda en el puerto **3307** del host para no chocar con un MySQL local:

```bash
docker compose up -d
```

**3. Arrancá la API.** Flyway aplica las migraciones pendientes al iniciar:

```bash
./mvnw spring-boot:run
```

✅ La API queda en **http://localhost:8080**.

<details>
<summary><b>⚙️ Variables de entorno</b></summary>

<br>

| Variable | Obligatoria | Uso | Valor por defecto |
|---|:---:|---|---|
| `DB_URL` | | URL JDBC de MySQL | `jdbc:mysql://localhost:3307/goblinmaster?...` |
| `DB_USERNAME` | ✅ | Usuario de la base (Docker Compose también lo crea) | — |
| `DB_PASSWORD` | ✅ | Contraseña de ese usuario | — |
| `MYSQL_ROOT_PASSWORD` | ✅ Docker | Contraseña de root del contenedor | — |
| `MYSQL_DATABASE` | | Nombre de la base que crea el contenedor | `goblinmaster` |
| `JWT_SECRET` | ✅ | Clave de firma de los tokens: al menos 32 bytes, en texto plano o Base64 | — |
| `JWT_EXPIRATION_MS` | | Duración del token | `3600000` (1 hora) |
| `IMAGE_SERVICE_URL` | | URL interna de `image-service` | `http://localhost:3100` |
| `IMAGE_SERVICE_TOKEN` | ✅ | Token con el que Spring llama a `/internal/*` del servicio (32+ caracteres; el mismo en los dos) | — |
| `IMAGE_URL_SIGNING_KEYS` | ✅ | Claves de las URL firmadas de personajes, `kid:secreto[,kid:secreto]` (las mismas en los dos) | — |
| `IMAGE_ORPHAN_SWEEP_ENABLED` | | El barrido borra del servicio los archivos que la base no conoce. Solo con un servicio exclusivo de esa base | `false` |
| `CORS_ALLOWED_ORIGINS` | | Origen público del frontend (separados por coma si hay varios). Hace falta también en producción: detrás del proxy de Next, el backend recibe el `Origin` del navegador | `http://localhost:3000` |
| `SERVER_PORT` | | Puerto HTTP | `8080` |
| `JPA_SHOW_SQL` | | Imprimir el SQL generado | `false` |
| `AUTH_COOKIE_SECURE` | | Marca las cookies de sesión como `Secure`. Va en `true` en producción (HTTPS) | `false` |
| `RATE_LIMIT_LOGIN_PER_IP` | | Logins por IP cada 10 minutos | `30` |
| `RATE_LIMIT_LOGIN_FAILURES_PER_EMAIL` | | Logins fallidos por email cada 15 minutos | `5` |
| `RATE_LIMIT_REGISTER_PER_IP` | | Registros por IP por hora | `10` |
| `RATE_LIMIT_DICE_PER_MINUTE` | | Tiradas de dados por IP por minuto | `120` |
| `LEGAL_TERMS_VERSION` | | Versión de los Términos y la Política de privacidad que se guarda al registrarse. Tiene que coincidir con la fecha de `content/legal/es/` del front | `2026-12-12` |

✅ obligatoria

Ningún secreto tiene valor por defecto en `application.properties`. Si falta uno obligatorio, la aplicación no arranca.

</details>

<details>
<summary><b>👑 Crear el primer administrador</b></summary>

<br>

Ningún endpoint otorga el rol `ADMIN`, a propósito: el registro siempre crea usuarios `USER`. Para el primer administrador:

1. Registrá el usuario con `POST /auth/register` (con `acceptTerms: true`).
2. Promovelo en la base, por ejemplo desde MySQL Workbench conectado a `127.0.0.1:3307`:

   ```sql
   UPDATE users SET role = 'ADMIN' WHERE email = 'admin@ejemplo.com';
   ```

3. Volvé a hacer login: el token anterior todavía tiene el rol `USER`.

</details>

## 🧪 Build y tests

```bash
./mvnw test                     # tests unitarios (*Test), sin base de datos
./mvnw verify                   # unitarios + integración (*IT) + cobertura JaCoCo; necesita Docker
./mvnw -DskipTests package      # solo el .jar
java -jar target/goblinmaster-0.0.1-SNAPSHOT.jar
```

Los tests de integración levantan un MySQL 8.0 vacío con Testcontainers y aplican todas las migraciones, así que no usan la base de desarrollo ni el `.env`. La cobertura queda en `target/site/jacoco-merged/`. La matriz de casos y los resultados están en [`docs/testing.md`](docs/testing.md).

## 🚢 Producción

> Todavía no se desplegó. Antes de publicar hay que completar los documentos legales y hacerlos revisar.

- **Imagen:** `Dockerfile` multi-stage (compila con JDK 21, corre con JRE 21 y un usuario sin privilegios).
- **Perfil `prod`** (`SPRING_PROFILES_ACTIVE=prod`, `application-prod.properties`):
  - cookies `Secure`, logs en JSON (ECS) y cabeceras del proxy (`forward-headers-strategy=native`);
  - apagado ordenado, sin detalles en los errores;
  - `DB_URL` y `CORS_ALLOWED_ORIGINS` obligatorias.
- **Actuator:** solo `/actuator/health` (con `liveness` y `readiness`), sin detalles. No es accesible desde afuera: Caddy solo publica el front.
- **Despliegue de ejemplo** en `deploy/`: `docker-compose.prod.yml` con Caddy (HTTPS automático), front, backend, MySQL con TLS obligatorio y el servicio de imágenes con su volumen (Caddy le pasa `/media`; `/internal` no se publica); `backup.sh` y `restore.sh` copian y restauran la base y las imágenes.
- **Controlar las imágenes** después de restaurar: `docker compose run --rm api --check-images --exit-after-check`.
- **Tiempo real de la tesorería (SSE):** el stream responde `Cache-Control: no-transform` y `X-Accel-Buffering: no`, para que ningún proxy lo comprima ni retenga los eventos. Las conexiones viven en memoria: corré una sola instancia del backend (o agregá un canal compartido).
- **Importar el contenido oficial en producción:** `docker compose run --rm api --import-official --exit-after-import`.
- **Anuncios (Google AdSense):** el front ya está preparado y apagado. Se activan con `ADSENSE_CLIENT` y los IDs de bloque en `deploy/.env.production`, recompilando la imagen web.

Guía completa (HTTPS, secretos, migraciones, actualización, rollback, monitoreo, logs y copias): [`docs/despliegue.md`](docs/despliegue.md). Todas las variables: [`docs/variables-entorno.md`](docs/variables-entorno.md).

## 📁 Estructura

```
src/main/java/ar/utn/tup/goblinmaster
├── auth/           registro, login, /auth/me y el filtro JWT
├── users/          perfil propio, avatar y administración de usuarios
├── campaigns/      campañas, miembros, invitaciones, imagen y homebrew habilitado
│   ├── CampaignAccessService   chequeos compartidos de miembro y de dueño
│   ├── encounter/  último combate del gestor de iniciativa de cada campaña
│   └── xplog/      registros de experiencia por sesión
├── dice/           tiradas de dados: motor (engine/), historial general y de campaña
├── treasury/       tesorería: monederos, movimientos, permisos (TreasuryAccess),
│   ├── money/      cálculo de monedas en Java puro (vueltos, cambios, decimales)
│   └── stream/     tiempo real con SSE
├── characters/     personajes (PJ y PNJ) y su vínculo con campañas
│   └── sheet/      ficha vista desde una campaña: atributos personalizados y notas con visibilidad
├── magic/          conjuros, clases lanzadoras, escuelas y subescuelas
├── feats/          dotes, tipos y prerrequisitos (grupos y condiciones)
├── rules/          reglas oficiales y caseras
├── config/         seguridad y CORS
└── common/         errores (GlobalExceptionHandler, ApiError), images (cliente del
                    servicio de imágenes, URL firmadas, barrido y control),
                    i18n (idioma y mensajes) y seed (importador del contenido oficial)

image-service/      servicio de imágenes en Node (Fastify + sharp), con su propio README
```

## 🗃️ Modelo de datos

```mermaid
erDiagram
    users ||--o{ campaign_members : "participa"
    campaigns ||--o{ campaign_members : "tiene"
    users ||--o{ characters : "posee"
    characters ||--o{ campaign_characters : "se une"
    campaigns ||--o{ campaign_characters : "incluye"
    campaigns ||--o{ session_xp_log : "registra"
    spell_schools ||--o{ spells : "clasifica"
    spells ||--o{ spell_class_levels : "nivel por clase"
    feats ||--o{ prereq_groups : "exige"
    prereq_groups ||--o{ prereq_conditions : "contiene"
    spells ||--o{ spell_translations : "textos por idioma"
    feats ||--o{ feat_translations : "textos por idioma"
    rules ||--o{ rule_translations : "textos por idioma"
    campaigns }o--o{ spells : "campaign_spells"
    campaigns }o--o{ feats : "campaign_feats"
    campaigns }o--o{ rules : "campaign_rules"
    campaign_characters ||--o| wallets : "monedero del PJ"
    campaigns ||--o{ wallets : "fondos compartidos"
    wallets ||--o{ wallet_movement_entries : "asientos"
    wallet_movements ||--|{ wallet_movement_entries : "afecta"
    wallet_movements ||--o| wallet_movement_reveals : "revelado"
```

- **users** tiene un rol global `USER` o `ADMIN` y un `user_code` único para compartir.
- **campaign_members** asigna el rol `OWNER` o `PLAYER`. Cada campaña tiene **un único `OWNER`**, garantizado por un índice único.
- **Prerrequisitos de dotes:** dentro de un grupo se exigen todas las condiciones; entre grupos alcanza con cumplir uno.
- **Oficial o casero:** un conjuro, dote o regla es *oficial* si no tiene dueño (`owner_user_id` nulo) y *casero* si lo tiene. Las campañas habilitan contenido casero con las tablas `campaign_spells`, `campaign_feats` y `campaign_rules`.

## 🌐 Idiomas y contenido oficial

La API responde en **español o inglés**. El idioma se resuelve en cada petición (`LangParamLocaleResolver`), en este orden:

1. el parámetro `?lang=es|en`;
2. el encabezado `Accept-Language`;
3. `es` por defecto.

**Contenido traducible.** Los textos de conjuros, dotes y reglas viven en `spell_translations`, `feat_translations` y `rule_translations`, con una fila por idioma (`locale` = `es` o `en`). La tabla base guarda solo lo que no depende del idioma. Los catálogos chicos (escuelas, subescuelas y clases) usan columnas `name_es` y `name_en`.

- Si falta el idioma pedido, se usa el otro. La elección es **campo por campo**: un conjuro en español sin `duration` traducida muestra la duración en inglés.
- Las respuestas agregan `contentLocale` (el idioma de la fila usada), `availableLocales` y `alternateName` (el nombre en el otro idioma).
- Para crear o editar se envía `translations: { "es": {…}, "en": {…} }`, con al menos un idioma que tenga nombre. `GET /{id}/translations` devuelve las dos filas para el formulario.
- La búsqueda `q` encuentra por nombre en cualquiera de los dos idiomas.

**Mensajes.** Los errores de validación y de negocio salen de `messages.properties` (es) y `messages_en.properties`. Cada usuario guarda su idioma preferido en `users.locale` (`PATCH /api/users/me/preferences`).

<details>
<summary><b>📥 Importar el contenido oficial</b></summary>

<br>

El contenido oficial sale de dos proyectos de Foundry VTT: el **sistema PF1** (texto en inglés) y el módulo **pf1e-es** (traducción al español). Los dos usan GPLv3, y el texto del juego es OGL; los créditos están en `src/main/resources/seed/ATTRIBUTION.md`, con la sección 15 de la OGL de cada libro usado (la genera `tools/content-import/build_section15.py`; la misma lista se publica en `/legal/licencias`).

Por ahora solo se importan las entradas **que ya tienen traducción al español**: 1683 conjuros, 227 dotes y 151 reglas (una por sección del manual).

1. `tools/content-import/import_foundry.py` descarga las dos fuentes en commits fijos, une las entradas por su `_id` de Foundry y genera `src/main/resources/seed/official-content.json.gz`. El archivo generado ya está en el repositorio: este paso solo hace falta para actualizarlo. Ver `tools/content-import/README.md`.
2. El backend lo carga con:

   ```bash
   ./mvnw spring-boot:run -Dspring-boot.run.arguments="--import-official --server.port=8081"
   ```

   Hace *upsert* por `external_id`, así que se puede correr varias veces sin duplicar nada (~25 s). El puerto 8081 evita chocar con un backend que ya esté en 8080. Cuando el log dice que terminó, cortá el proceso.

</details>

## 🔐 Seguridad y roles

```mermaid
sequenceDiagram
    participant C as Cliente
    participant A as API
    participant DB as MySQL
    C->>A: POST /auth/login
    A->>DB: verifica credenciales
    A-->>C: { user } + cookies gm_session (HttpOnly), gm_auth y XSRF-TOKEN
    C->>A: GET /api/... (cookie gm_session)
    C->>A: POST/PUT/PATCH/DELETE (cookie + cabecera X-XSRF-TOKEN)
    A->>DB: lee rol, estado y token_version del usuario
    A-->>C: 200 · 401 sin sesión válida · 403 sin permiso o sin CSRF
```

- **Sesión en cookie.** El JWT viaja en la cookie `gm_session` (`HttpOnly`, `SameSite=Lax`, `Secure` con `AUTH_COOKIE_SECURE=true`), así que el JavaScript del navegador no lo puede leer. `gm_auth=1` solo le avisa al front que hay sesión. Para Postman y los tests sigue valiendo `Authorization: Bearer <token>`: el token se copia de la cookie.
- **CSRF.** Con la cookie de sesión, toda escritura exige la cabecera `X-XSRF-TOKEN` con el valor de la cookie `XSRF-TOKEN` (patrón *double submit*). Las peticiones con Bearer no lo necesitan.
- **Revocación.** El JWT lleva `tv` (`users.token_version`). `POST /auth/logout` y la baja de cuenta lo incrementan, así que la sesión se cierra en todos los dispositivos.
- **Límite de intentos.** Login y registro responden `429` con `Retry-After` si se pasa el límite por IP o por email (en memoria; con varias instancias habría que llevarlo a Redis). La IP sale de `X-Forwarded-For`, así que el backend no debe quedar expuesto directo a Internet.

- **Cabeceras de seguridad.** Toda respuesta lleva `Content-Security-Policy: default-src 'none'; frame-ancestors 'none'`, `X-Content-Type-Options`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, `Permissions-Policy` y `Cache-Control: no-store`; HSTS en las respuestas por https.
- **CORS.** Solo se aceptan los orígenes de `CORS_ALLOWED_ORIGINS`. Una escritura con otro `Origin` recibe `403`.

El informe completo (base de datos, cabeceras, dependencias y matriz de amenazas) está en [`docs/seguridad.md`](docs/seguridad.md).

**Legal:** los borradores de términos, privacidad, cookies, propiedad intelectual (Paizo, OGL, licencias), normas de la comunidad y baja de cuenta están en el front (`content/legal/es/`, publicados en `/legal`).

- **El rol se lee de la base en cada petición**, no del token. Un usuario desactivado pierde el acceso aunque su token siga vigente.
- El login responde siempre "Credenciales inválidas", así no revela si el email existe.

| Rol | Alcance | Puede |
|---|---|---|
| `ADMIN` | global | Crear contenido oficial y administrar usuarios |
| `USER` | global | Todo lo demás |
| `OWNER` | campaña | Editar la campaña, gestionar jugadores, registrar XP y habilitar contenido casero |
| `PLAYER` | campaña | Consultar la campaña, crear y editar sus propios PJ y escribir notas (personales, para toda la mesa, solo entre jugadores o con el director) |

El contenido casero lo ve solo su autor o los miembros de una campaña donde está habilitado. Para cualquier otro usuario responde `404`.

<details>
<summary><b>⚠️ Formato de error</b></summary>

<br>

Todas las respuestas de error usan el mismo cuerpo. `message` y `fieldErrors` vienen en el idioma de la petición:

```json
{
  "timestamp": "2026-12-04T12:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Revisá los campos marcados",
  "path": "/api/campaigns",
  "fieldErrors": { "name": "Ingresá un nombre" }
}
```

| Situación | Código |
|---|:---:|
| Validación | `400` |
| Sin autenticar | `401` |
| Sin permiso | `403` |
| No encontrado | `404` |
| Conflicto (dato duplicado o en uso) | `409` |
| Archivo demasiado grande (más de 5 MB) | `413` |
| Error no previsto (el detalle queda solo en el log) | `500` |

</details>

## 📡 Endpoints

🌐 público · 🔑 con sesión · 👥 miembro de la campaña · 🏰 OWNER · 👑 ADMIN

<details>
<summary><b>Autenticación y usuarios</b></summary>

<br>

| Método | Ruta | Acceso |
|---|---|---|
| `POST` | `/auth/register` | 🌐 `{username, email, password, acceptTerms}`: sin `acceptTerms: true` responde 400. Guarda la versión aceptada y la fecha |
| `POST` | `/auth/login` | 🌐 |
| `POST` | `/auth/logout` (cierra la sesión en todos los dispositivos y borra las cookies) | 🌐 |
| `GET` | `/auth/me` | 🔑 |
| `GET` `PATCH` | `/api/users/me` | 🔑 |
| `DELETE` | `/api/users/me` (`{ "password": "…" }`): baja de la propia cuenta, ver abajo | 🔑 |
| `POST` | `/api/users/me/avatar` (multipart `file`) | 🔑 |
| `PATCH` | `/api/users/me/preferences` (`{ "locale": "es" \| "en" }`) | 🔑 |
| `GET` | `/api/users`, `/api/users/all` | 👑 |
| `POST` | `/api/users` | 👑 |
| `DELETE` | `/api/users/{id}` | 👑 |
| `POST` | `/api/users/{id}/restore` (no aplica a cuentas dadas de baja por su titular) | 👑 |

**Baja de cuenta.** Las campañas que dirige pasan al jugador más antiguo, o se archivan si no tienen jugadores. Su contenido casero se borra, también de las campañas. Sus personajes quedan como PNJ del director, y los que no están en ninguna campaña se borran (borrado lógico). Sus notas personales se borran; las demás quedan sin autor. La fila del usuario se anonimiza (`deleted-<id>@invalid`, `usuario-eliminado-<id>`), se desactiva y pierde su avatar (se borra del servicio de imágenes).

</details>

<details>
<summary><b>Campañas</b></summary>

<br>

| Método | Ruta | Acceso |
|---|---|---|
| `POST` | `/api/campaigns` | 🔑 quien la crea queda como OWNER |
| `GET` | `/api/campaigns` (filtros `status`: `all`, `active` o `archived`; `name`) y `/api/campaigns/my` | 🔑 solo las campañas de las que es miembro |
| `GET` | `/api/campaigns/recent?limit=` (1 a 20, 4 por defecto): las últimas que abrió el usuario, con `lastOpenedAt` | 🔑 |
| `POST` | `/api/campaigns/{id}/opened`: registra que el usuario la abrió (204; vale también si está archivada) | 👥 |
| `GET` `PUT` `DELETE` | `/api/campaigns/{id}/encounter`: último combate del gestor de iniciativa (uno por campaña). `GET` da 204 si no hay; `PUT` reemplaza el combate y exige la `version` que se cargó (409 si otro dispositivo lo cambió); `DELETE` es "empezar de cero". Con la campaña archivada solo se puede leer | 🏰 |
| `GET` | `/api/campaigns/{id}` | 👥 |
| `PATCH` `DELETE` | `/api/campaigns/{id}` | 🏰 |
| `POST` | `/api/campaigns/join` (`{ "code": "…" }`) | 🔑 |
| `GET` | `/api/campaigns/{id}/members` (el email solo aparece en la fila propia) | 👥 |
| `POST` | `/api/campaigns/{id}/members` (`{ "userCode": "USR-…" }`) | 🏰 |
| `POST` | `/api/campaigns/{id}/leave` (el director primero tiene que cederla) | 👥 |
| `POST` | `/api/campaigns/{id}/join-code` (código nuevo; el anterior deja de valer) | 🏰 |
| `DELETE` | `/api/campaigns/{id}/members/{userId}` | 🏰 |
| `POST` | `/api/campaigns/{id}/transfer-owner` | 🏰 |
| `GET` | `/api/campaigns/{id}/characters` | 👥 |
| `DELETE` | `/api/campaigns/{id}/characters/{characterId}` | 🏰 |
| `GET` | `/api/campaigns/{id}/characters/{characterId}`: ficha vista desde la campaña (datos, atributos visibles para quien pide y permisos: `canEdit`, `viewerIsDm`, `readOnly`). Un PNJ oculto responde 404 a los jugadores | 👥 |
| `PATCH` | `/api/campaigns/{id}/characters/{characterId}/visibility` `{visibleToPlayers}`: mostrar u ocultar un PNJ a los jugadores | 🏰 |
| `POST` `PATCH` `DELETE` | `/api/campaigns/{id}/characters/{characterId}/attributes[/{attributeId}]`: atributos `{name, value, valueType: TEXT\|NUMBER\|BOOLEAN, displayOrder, dmOnly}`. Los públicos son del personaje y se ven en todas sus campañas; los `dmOnly` son de esta campaña y solo los ve y edita el director | quien puede editar el personaje; `dmOnly`: 🏰 |
| `GET` `POST` `PATCH` `DELETE` | `/api/campaigns/{id}/characters/{characterId}/notes[/{noteId}]`: notas `{title, content, visibility}`. La lista trae solo las que el usuario puede leer (ver abajo). Las edita su autor; el director también puede borrar las que lee | 👥 |
| `POST` | `/api/campaigns/{id}/image` (multipart `file`) | 🏰 |
| `GET` | `/api/campaigns/{id}/homebrew` | 👥 |
| `POST` `DELETE` | `/api/campaigns/{id}/homebrew/{spells\|feats\|rules}/{itemId}` | 🏰 |
| `GET` | `/api/campaigns/{id}/xp-logs` | 👥 paginado |
| `GET` | `/api/campaigns/{id}/xp-logs/by-participant/{userId}` | 👥 |
| `POST` | `/api/campaigns/{id}/xp-logs` | 🏰 el autor sale del token |

**Campañas archivadas:** son de solo lectura. Las escrituras (miembros, personajes, XP, contenido casero, portada, edición) responden `409` hasta que el director la reactive con `PATCH { "active": true }`.

</details>

<details>
<summary><b>Tiradas de dados</b></summary>

<br>

El backend calcula todas las tiradas con un parser propio (sin `eval`) y `SecureRandom`. Fórmula: dados y números con `+` o `-` (`1d20+5`, `2d6+1d4-1`), con `kh`/`kl` opcional (`2d20kh1`, `4d6kl1`). Topes: 100 caracteres, 20 términos, 200 dados, de 2 a 1000 caras. Cada tirada admite modificadores con nombre `{label, value}`. Detalle en [`docs/arquitectura.md`](docs/arquitectura.md#3-tiradas).

**Etapa 5 de la reforma (integración):** el código de invitación (`joinCode`) solo le llega al director; transferir una campaña archivada da `409`; un `Content-Type` no soportado da `415`, un `Accept` imposible `406`, y una subida mal formada, un `sort` inexistente o un CHECK violado, `400` (antes, `500`). La matriz de permisos está en [`docs/arquitectura.md`](docs/arquitectura.md#5-matriz-de-permisos).

| Método | Ruta | Acceso |
|---|---|---|
| `POST` | `/api/dice/roll` `{formula, modifiers, label}`: con sesión guarda una tirada general (201); sin sesión solo responde (200, `id` null). Límite por IP (`RATE_LIMIT_DICE_PER_MINUTE`) | 🌐 |
| `GET` `DELETE` | `/api/dice/rolls?limit&before`: mi historial general / vaciarlo | 🔑 |
| `POST` | `/api/campaigns/{id}/rolls` `{formula, modifiers, label, characterId?, visibility: PUBLIC\|SECRET, inCombat}`. Un jugador solo tira públicas y con un PJ propio; `SECRET` es del director | 👥 |
| `POST` | `/api/campaigns/{id}/rolls/group` `{formula, label, attributeName?, visibility, inCombat, modifiers, targets[1..30]{characterId?\|name?, modifiers}}`: fórmula + atributo numérico de cada ficha + modificadores para todos y por objetivo. Los atributos `dmOnly` solo cuentan en una secreta | 🏰 |
| `GET` | `/api/campaigns/{id}/rolls?limit&before&filter=all\|public\|secret\|mine` y `/rolls/{rollId}`. A un jugador las secretas no le llegan (se filtran en la consulta; por id dan 404) y los PNJ ocultos salen anónimos (`hiddenCharacter`) | 👥 (`secret`: 🏰) |

Con la campaña archivada se puede leer el historial, pero no tirar (409).

</details>

<details>
<summary><b>Tesorería</b></summary>

<br>

Monederos por personaje (uno por vínculo personaje–campaña) y fondos compartidos (el fondo del grupo, un cofre, una deuda). Las monedas se guardan **físicas por denominación** (PT, PO, PP, PC): 15 PO siguen siendo 15 PO, nunca se normalizan hacia arriba. Un monto con decimales baja a las monedas menores (175,5 PO = 175 PO y 5 PP), y un pago sin el cambio justo se hace con vuelto. Todo en enteros (`BIGINT`), sin `float`. El historial es inmutable: un error se deshace con una corrección.

- **Visibilidad:** el director ve todo. El jugador ve sus monederos, los saldos que otros pusieron en `PARTY` (sin su historial) y los fondos `PARTY`. Un PNJ oculto sale anónimo.
- **Integridad:** cada operación bloquea sus monederos (`SELECT … FOR UPDATE`, en orden de id) en `READ_COMMITTED`. El header **`Idempotency-Key`** es obligatorio en las operaciones: la misma clave con el mismo pedido devuelve el movimiento original (200), y con otro pedido da 409.
- **Robos del director** (`THEFT`): si el jugador no se da cuenta (Percepción < CD, o sin tirada), el movimiento queda oculto para los jugadores hasta que el director lo revela. El saldo baja igual.
- **Tiempo real (SSE):** cada cambio se avisa después del commit, solo con los ids que cada uno puede ver. Un robo oculto solo avisa el cambio de saldo. Propiedades: `app.treasury.stream.timeout-ms` (15 min), `max-per-user` (5) y `heartbeat-ms` (25 s). Las conexiones viven en memoria: con varias instancias haría falta un canal compartido.

Diseño y garantías en [`docs/arquitectura.md`](docs/arquitectura.md#4-tesorería).

| Método | Ruta (bajo `/api/campaigns/{id}/treasury`) | Acceso |
|---|---|---|
| `GET` | `/`: resumen (monederos visibles, fondos, destinos de transferencia, total) | 👥 |
| `PATCH` | `/settings` `{playersCanTransfer}`: transferencias entre jugadores | 🏰 |
| `GET` | `/wallets/{walletId}` | 👥 (si ve el saldo) |
| `PATCH` | `/wallets/{walletId}/visibility` `{visibility: PRIVATE\|PARTY}` | dueño del PJ o 🏰 |
| `POST` `PATCH` | `/wallets`, `/wallets/{walletId}` `{name, description, visibility, playersCanDeposit, playersCanWithdraw}`: fondos compartidos | 🏰 |
| `POST` | `/wallets/{walletId}/archive`, `/restore` | 🏰 |
| `POST` | `/movements` `{type, sourceWalletId?, targetWalletId?, coins{pt,po,pp,pc}, exchangeFrom?, exchangeTo?, exchangeAmount?, description?, perception?{dc,result}}` con `Idempotency-Key`. Tipos: `DEPOSIT`, `WITHDRAWAL`, `TRANSFER`, `EXCHANGE`; `ADJUSTMENT` y `THEFT` solo el director | 👥 |
| `POST` | `/movements/preview`: el mismo cálculo y los mismos permisos, sin guardar (en un robo, si el jugador se da cuenta) | 👥 |
| `POST` | `/movements/{movementId}/correct` `{description?}` con `Idempotency-Key`: lo deshace por valor, una sola vez | 🏰 |
| `POST` | `/movements/{movementId}/reveal`: muestra a los jugadores un robo oculto y su corrección | 🏰 |
| `GET` | `/movements?walletId&characterId&type&from&to&before&limit`: historial, del más nuevo al más viejo; los movimientos ocultos se filtran en la consulta | 👥 |
| `GET` | `/stream`: eventos SSE `ready`, `movement`, `reveal`, `wallet` y `settings` con `{walletIds, movementId}` | 👥 |

Con la campaña archivada se puede leer, pero no operar (409). El monedero de un personaje que se quita de la campaña queda congelado; si vuelve, recupera el mismo.

</details>

<details>
<summary><b>Personajes</b></summary>

<br>

| Método | Ruta | Acceso |
|---|---|---|
| `POST` | `/api/characters` | 🔑 el dueño sale del token |
| `GET` | `/api/characters` | 🔑 solo los propios |
| `GET` `PATCH` `DELETE` | `/api/characters/{id}` | creador o jugador asignado. El OWNER de una campaña que lo contiene lo lee (aunque esté archivada) y lo edita solo si la campaña está activa; no lo da de baja entero: lo quita de su campaña (`403` `error.character.deleteForbidden`) |
| `POST` | `/api/characters/{id}/campaigns/{campaignId}` | miembro de la campaña y dueño del personaje, u OWNER. Un PNJ solo lo suma el OWNER, y entra oculto para los jugadores |
| `POST` | `/api/characters/{id}/image` (multipart `file`): imagen del personaje | quien puede editarlo |

Los personajes guardan una ficha opcional (raza, clase, nivel, afiliación, ubicación, descripción, información adicional e imagen) que vale en todas sus campañas. El jugador de un PJ edita su ficha, pero no lo reasigna ni lo vuelve PNJ: eso lo decide quien lo creó o el director.

**Visibilidad de las notas** (una nota es de un personaje dentro de una campaña):

| `visibility` | La escribe | La leen |
|---|---|---|
| `DM_PRIVATE` | el director | solo el director |
| `SHARED` | cualquiera | toda la mesa |
| `PERSONAL` | un jugador | solo su autor (el director no) |
| `PLAYERS` | un jugador | los jugadores (el director no) |
| `PLAYER_DM` | cualquiera | el autor, el director y el jugador del personaje; no los demás jugadores. El director solo puede usarla si el personaje tiene un jugador en la campaña |

</details>

<details>
<summary><b>Conjuros</b></summary>

<br>

| Método | Ruta | Acceso |
|---|---|---|
| `GET` | `/api/magic/spells?q=&official=&limit=` | 🌐 sin sesión, o con `official=true`, devuelve solo los oficiales; con sesión agrega los propios. Con `limit` (1 a 200) devuelve como máximo esa cantidad, primero los nombres que empiezan con `q`. La cabecera `X-Total-Count` trae siempre el total |
| `GET` | `/api/magic/spells/{id}` | 🌐 (los caseros siguen las reglas de visibilidad) |
| `GET` | `/api/magic/spells/by-class/{classId}` | 🌐 incluye el nivel por clase en `classLevels` |
| `GET` | `/api/magic/spells/by-class/{classId}/level/{level}` | 🌐 |
| `GET` | `/api/magic/spells/mine` | 🔑 |
| `POST` | `/api/magic/spells` | 🔑 lo que crea un ADMIN queda oficial |
| `PUT` `DELETE` | `/api/magic/spells/{id}` | dueño o 👑 |
| `GET` | `/api/magic/spells/{id}/translations` | dueño o 👑 |
| `GET` | `/api/magic/spell-classes` | 🌐 |
| `POST` | `/api/magic/spell-classes` | 👑 |
| `GET` | `/api/magic/spell-schools`, `/{id}`, `/{id}/subschools` | 🌐 |

Las rutas heredadas `/api/magic/spells/{id}/campaigns/{campaignId}` y `/api/magic/spells/campaigns/{campaignId}/…` siguen disponibles y requieren sesión. El frontend usa las rutas `/homebrew` de campaña.

</details>

<details>
<summary><b>Dotes</b></summary>

<br>

| Método | Ruta | Acceso |
|---|---|---|
| `GET` | `/api/feats?page=&size=&tipo=&tipos=&q=` | 🌐 paginado: 12 por defecto, máximo 50; `q` busca por nombre |
| `GET` | `/api/feats/{id}` | 🌐 (las caseras siguen las reglas de visibilidad) |
| `GET` | `/api/feats/mine` | 🔑 |
| `POST` | `/api/feats` | 🔑 `official: true` solo lo puede usar un ADMIN |
| `PUT` `DELETE` | `/api/feats/{id}` | dueño o 👑. Borrar una dote que es prerrequisito de otra devuelve `409` |
| `GET` | `/api/feats/{id}/translations` | dueño o 👑 |

</details>

<details>
<summary><b>Reglas</b></summary>

<br>

| Método | Ruta | Acceso |
|---|---|---|
| `GET` | `/api/rules` | 🌐 solo oficiales |
| `GET` | `/api/rules/{id}` | 🌐 (las caseras siguen las reglas de visibilidad) |
| `GET` | `/api/rules/mine` | 🔑 |
| `POST` | `/api/rules` | 🔑 queda casera |
| `POST` | `/api/rules/official` | 👑 |
| `PATCH` `DELETE` | `/api/rules/{id}` | dueño o 👑 |
| `GET` | `/api/rules/{id}/translations` | dueño o 👑 |

</details>

## 🧬 Migraciones (Flyway)

- Los archivos se nombran `V<n>__descripcion_en_snake_case.sql`, con un número mayor que el último aplicado.
- **Nunca se edita una migración ya aplicada.** Cualquier cambio va en una migración nueva.
- Son idempotentes cuando el cambio puede existir de antes: consultan `INFORMATION_SCHEMA` y ejecutan con `PREPARE`/`EXECUTE`.
- No se borran datos. Si hace falta normalizar, se corrige con `UPDATE` antes de agregar la restricción.

<details>
<summary><b>Qué cambia de V35 a V44</b></summary>

<br>

| Versión | Cambio |
|---|---|
| V35 | Agrega la columna `spells.summary`, que la entidad ya usaba y no existía (impedía arrancar sobre una base nueva) |
| V36 | Agrega `characters.created_by_user_id` con su backfill y FK |
| V37 | Elimina índices duplicados en `campaign_members`, `campaigns` y tablas de homebrew |
| V38 | Ensancha `campaigns.image_url` (500), `game_system` y `setting` (120), y `updated_at` pasa a `TIMESTAMP(6)` |
| V39 | `users.user_code`: completa nulos y duplicados, y lo hace NOT NULL y único |
| V40 | `ON DELETE CASCADE` desde conjuros y dotes hacia sus tablas dependientes |
| V41 | Sincroniza `campaigns.owner_id` con el miembro OWNER y exige un solo OWNER por campaña |
| V42 | `feats.original_name` pasa a ser único por dueño, así una dote casera puede repetir el nombre de una oficial |
| V43 | Índices para las consultas frecuentes: conjuros por clase y nivel, dotes por tipo y nombre, personajes por usuario |
| V44 | Restricciones CHECK (nivel de conjuro 0–9, PG máximos ≥ 0, XP ≥ 0) y unicidad de los grupos de prerrequisitos. Cada una se agrega solo si los datos existentes la cumplen |

</details>

<details>
<summary><b>Qué cambia de V45 a V57 (idiomas, sesión, restricciones, términos, recientes, combate, fichas, tiradas y FK)</b></summary>

<br>

| Versión | Cambio |
|---|---|
| V45 | Crea `spell_translations`, `feat_translations` y `rule_translations`, y `external_id` único en conjuros, dotes y reglas. Copia los textos existentes a filas `es`; `original_name` pasa a una fila `en` |
| V46 | Borra de las tablas base las columnas de texto que pasaron a las traducciones, incluido `feats.original_name` |
| V47 | Escuelas, subescuelas y clases: `name` pasa a `name_es`, se agrega `name_en`, y las subescuelas ganan un `code` |
| V48 | Agrega `GENERAL` a los tipos de dote |
| V49 | `users.locale` (`es` por defecto) |
| V50 | `users.token_version` (revocación de sesiones), `users.created_at` y `users.deleted_at` (baja de cuenta) |
| V51 | Restricciones CHECK: iniciativa base entre -100 y 100, XP por sesión hasta 10.000.000 y `token_version` ≥ 0 |
| V52 | `users.terms_accepted_at` y `users.terms_version`: constancia de la aceptación de los Términos y la Política de privacidad al registrarse |
| V53 | `campaign_members.last_opened_at` (nullable) e índice `(user_id, last_opened_at)`: "últimas campañas usadas" del dashboard. Es un dato del miembro: no toca `campaigns.updated_at` |
| V54 | `campaign_encounters` (uno por campaña, con `round_number` y `version` para el control de concurrencia) y `campaign_encounter_combatants` (posición, personaje opcional, PG, iniciativa, turno y derribado, con CHECKs de rango). Guarda el último combate de cada campaña; el combate sin campaña no se guarda en el backend |
| V55 | Ficha en `characters` (imagen, descripción, raza, clase, nivel 0–100, afiliación, ubicación, información adicional, `updated_at`), `campaign_characters.visible_to_players` (los vínculos existentes quedan visibles; los PNJ nuevos entran ocultos), `character_attributes` (`campaign_id` nulo = del personaje; los `dm_only` exigen campaña) y `character_notes` (por campaña y personaje, con `visibility` y autor que pasa a NULL si se da de baja) |
| V56 | `dice_rolls` (la operación: campaña opcional, autor que pasa a NULL si se da de baja, `kind` SINGLE/GROUP, `visibility` PERSONAL/PUBLIC/SECRET, situación, fórmula base, atributo y ronda del combate; CHECK: sin campaña ⇔ PERSONAL) y `dice_roll_results` (un resultado por objetivo, con nombre copiado, fórmula completa, total y desglose en JSON) |
| V57 | Las FK `fk_ca_campaign`, `fk_cn_campaign` y `fk_dr_campaign` (de V55 y V56) pasan de `CASCADE` a `NO ACTION`, como el resto del lado de la campaña: las campañas se archivan y un `DELETE` manual tiene que fallar. No toca filas |

</details>

<details>
<summary><b>Qué cambia en V58 y V59 (tesorería)</b></summary>

<br>

| Versión | Cambio |
|---|---|
| V58 | `wallets` (de personaje, colgado de `campaign_characters`, o de entidad; saldo por denominación, visibilidad, permisos de aporte y retiro), `wallet_movements` (cabecera inmutable, con `idempotency_key` única por autor y hash del pedido), `wallet_movement_entries` (un asiento por monedero, con la variación y el saldo resultante) y `treasury_settings`. Todo `BIGINT`, con CHECK de saldos, montos y forma de cada tipo. Sin triggers: el usuario de la app no puede crearlos con el binlog activo |
| V59 | Tipo `THEFT`; columnas `concealed`, `theft_dc`, `theft_perception` y `theft_noticed`, con sus CHECK; tabla `wallet_movement_reveals` (revelar un robo agrega una fila, no edita el movimiento) |

</details>

<details>
<summary><b>Qué cambia de V60 a V62 (imágenes propias y retiro de Cloudinary)</b></summary>

<br>

| Versión | Cambio |
|---|---|
| V60 | `images` (UUID, categoría, visibilidad `PUBLIC`/`SIGNED`, estado `PENDING`/`ACTIVE`/`DELETE_PENDING`/`DELETED`, dimensiones y bytes; las filas no se borran) y una FK `UNIQUE` por entidad: `users.avatar_image_id`, `campaigns.image_id`, `characters.image_id`. Las columnas de Cloudinary siguen: sin imagen propia, la respuesta devuelve la URL vieja |
| V61 | `image_migrations`: una fila por URL de Cloudinary, con la imagen nueva, el estado (`PENDING` → `DOWNLOADED` → `STORED` → `VERIFIED` → `COMPLETED`, o `FAILED`/`SUPERSEDED`), los intentos, el último error y los bytes medidos. Deshacer una fila es poner la FK de la entidad en `NULL` |
| V62 | Retiro de Cloudinary: borra `users.avatar_url`/`avatar_public_id` y `image_url`/`image_public_id` de `campaigns` y `characters`. Antes falla si queda alguna entidad sin migrar, y copia a `image_migrations` (como `SUPERSEDED`) toda URL vieja que faltara. `image_migrations` queda como registro de los archivos de Cloudinary, que no se borran |

</details>

<details>
<summary><b>🩹 Recuperación ante errores de checksum</b></summary>

<br>

El historial tiene un hueco en V18 y V19, y V29 fue modificada después de aplicarse en algunas bases. Si al arrancar Flyway informa un error de *checksum* o de versiones faltantes en una base local:

- **Si la base local tiene datos que querés conservar**, registrá el estado actual sin tocar datos:

  ```bash
  ./mvnw flyway:repair -Dflyway.url="$DB_URL" -Dflyway.user="$DB_USERNAME" -Dflyway.password="$DB_PASSWORD"
  ```

- **Si los datos locales no importan**, recreá la base desde cero. ⚠️ Esto **borra el volumen de MySQL local**:

  ```bash
  docker compose down -v
  docker compose up -d
  ```

Para ver el estado de las migraciones: `./mvnw flyway:info` con los mismos parámetros.

</details>

---

<div align="center">
<sub>Hecho con ☕ y 🎲 para directores de juego de Pathfinder.</sub>
</div>
