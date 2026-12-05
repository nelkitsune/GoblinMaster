# Goblin Master · API

Backend de **Goblin Master**, un asistente para directores de juego de *Pathfinder*. Este repositorio expone una API REST con:

- autenticación por JWT;
- campañas con jugadores, personajes y registro de experiencia;
- el compendio de conjuros, dotes y reglas;
- contenido casero (*homebrew*) que cada usuario crea y habilita en sus campañas.

El frontend está en el repositorio `globinMasterFront` (Next.js) y consume esta API.

## Stack

| Componente | Versión |
|---|---|
| Java | 21 |
| Spring Boot | 3.5.6 (Web, Security, Data JPA, Validation) |
| MySQL | 8.0 (con Docker) |
| Flyway | migraciones versionadas en `src/main/resources/db/migration` |
| JJWT | 0.11.5 |
| Cloudinary | `cloudinary-http44` 1.39.0, para avatares e imágenes de campaña |
| Lombok | generación de getters, setters y builders |

Hibernate trabaja en modo `ddl-auto=validate`: el esquema lo define **solo Flyway**, nunca Hibernate.

## Requisitos

- JDK 21.
- Docker con Docker Compose, para la base de datos local.
- Una cuenta de Cloudinary, solo si vas a subir imágenes. Sin ella la aplicación arranca igual, pero las subidas fallan.

No hace falta instalar Maven: el repositorio incluye el wrapper (`./mvnw`, o `mvnw.cmd` en Windows).

## Puesta en marcha

1. Copiá el archivo de ejemplo y completá los valores:

   ```bash
   cp .env.example .env
   ```

   El archivo `.env` no se versiona. Spring Boot lo lee al arrancar (`spring.config.import=optional:file:.env[.properties]`) y Docker Compose también lo usa.

2. Levantá MySQL. Queda expuesto en el puerto **3307** del host para no chocar con un MySQL local:

   ```bash
   docker compose up -d
   ```

3. Arrancá la API. Flyway aplica las migraciones pendientes al iniciar:

   ```bash
   ./mvnw spring-boot:run
   ```

La API queda en `http://localhost:8080`.

### Variables de entorno

| Variable | Obligatoria | Uso | Valor por defecto |
|---|---|---|---|
| `DB_URL` | no | URL JDBC de MySQL | `jdbc:mysql://localhost:3307/goblinmaster?...` |
| `DB_USERNAME` | sí | Usuario de la base (Docker Compose también lo crea) | — |
| `DB_PASSWORD` | sí | Contraseña de ese usuario | — |
| `MYSQL_ROOT_PASSWORD` | sí, para Docker | Contraseña de root del contenedor | — |
| `MYSQL_DATABASE` | no | Nombre de la base que crea el contenedor | `goblinmaster` |
| `JWT_SECRET` | sí | Clave de firma de los tokens: al menos 32 bytes, en texto plano o Base64 | — |
| `JWT_EXPIRATION_MS` | no | Duración del token | `3600000` (1 hora) |
| `CLOUDINARY_CLOUD_NAME` | para imágenes | Credenciales de Cloudinary | — |
| `CLOUDINARY_API_KEY` | para imágenes | Credenciales de Cloudinary | — |
| `CLOUDINARY_API_SECRET` | para imágenes | Credenciales de Cloudinary | — |
| `CORS_ALLOWED_ORIGINS` | no | Orígenes del frontend, separados por coma | `http://localhost:3000` |
| `SERVER_PORT` | no | Puerto HTTP | `8080` |
| `JPA_SHOW_SQL` | no | Imprimir el SQL generado | `false` |

Ningún secreto tiene valor por defecto en `application.properties`. Si falta uno obligatorio, la aplicación no arranca.

## Build y tests

```bash
./mvnw clean package       # compila, corre los tests y genera target/GoblinMaster-0.0.1-SNAPSHOT.jar
java -jar target/GoblinMaster-0.0.1-SNAPSHOT.jar
```

- Los tests unitarios (`CampaignAccessServiceTest`, `CharacterServiceTest`) no necesitan base de datos:

  ```bash
  ./mvnw test -Dtest='CampaignAccessServiceTest,CharacterServiceTest'
  ```

- `GoblinMasterApplicationTests` levanta el contexto completo, así que necesita MySQL corriendo y el `.env` completo.
- Para compilar sin correr tests: `./mvnw -DskipTests package`.

## Estructura

```
src/main/java/ar/utn/tup/goblinmaster
├── auth/           registro, login, /auth/me y el filtro JWT (auth/security)
├── users/          perfil propio, avatar y administración de usuarios
├── campaigns/      campañas, miembros, código de invitación, imagen, homebrew habilitado
│   ├── CampaignAccessService   chequeos compartidos de miembro y de dueño
│   └── xplog/      registros de experiencia por sesión
├── characters/     personajes (PJ y PNJ) y su vínculo con campañas
├── magic/          conjuros, clases lanzadoras, escuelas y subescuelas
├── feats/          dotes, tipos y prerrequisitos (grupos y condiciones)
├── rules/          reglas oficiales y caseras
├── config/         seguridad, CORS y Cloudinary
└── common/web/     GlobalExceptionHandler y formato de error ApiError
```

## Modelo de datos

- **users**: usuario con rol global `USER` o `ADMIN` y un `user_code` único para compartir.
- **campaigns**: campaña con un dueño (`owner_id`), código de invitación (`join_code`), estado activo o archivado e imagen de portada.
  - **campaign_members**: relación usuario–campaña con rol `OWNER` o `PLAYER`. Una campaña tiene un único `OWNER`; lo garantiza un índice único desde V41.
- **characters**: personajes con `user_id` (dueño) y `created_by_user_id`.
  - **campaign_characters**: vincula personajes con campañas. El borrado es lógico (*soft delete*).
- **session_xp_log**: registro de experiencia otorgada en una campaña.
- **spells**: conjuros.
  - **spell_class_levels**: nivel del conjuro para cada clase.
  - **spell_schools** y **spell_subschools**: escuelas y subescuelas.
- **feats**: dotes.
  - **prereq_groups** y **prereq_conditions**: prerrequisitos. Dentro de un grupo se exigen todas las condiciones; entre grupos alcanza con cumplir uno.
- **rules**: reglas.

Conjuros, dotes y reglas son **oficiales** cuando no tienen dueño (`owner_user_id` nulo) y **caseros** cuando sí lo tienen. Una campaña habilita contenido casero mediante tres tablas de unión: `campaign_spells`, `campaign_feats` y `campaign_rules`.

## Seguridad y roles

- **Autenticación.** `POST /auth/login` devuelve un JWT; el cliente lo envía como `Authorization: Bearer <token>`.
  - El rol se lee de la base en cada petición, no del token. Un usuario desactivado deja de tener acceso aunque su token siga vigente.
  - Una petición sin token o con un token inválido recibe `401`. Un usuario sin permiso recibe `403`.
  - El login responde siempre "Credenciales inválidas", así no revela si el email existe.
- **Roles globales.**
  - `ADMIN`: crea contenido oficial y administra usuarios.
  - `USER`: el resto.
- **Roles de campaña.**
  - `OWNER`: edita la campaña, gestiona jugadores, registra experiencia y habilita contenido casero.
  - `PLAYER`: consulta la campaña y gestiona sus propios personajes.
- **Visibilidad del contenido casero.** Lo ve solo su autor o los miembros de una campaña donde está habilitado. Para cualquier otro usuario responde `404`.

### Formato de error

Todas las respuestas de error usan el mismo cuerpo:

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
|---|---|
| Validación | `400` |
| Sin autenticar | `401` |
| Sin permiso | `403` |
| No encontrado | `404` |
| Conflicto (dato duplicado o en uso) | `409` |
| Archivo demasiado grande (más de 5 MB) | `413` |
| Error no previsto | `500` con mensaje genérico; el detalle queda solo en el log |

## Endpoints

"Público" significa que no requiere sesión.

### Autenticación y usuarios

| Método | Ruta | Acceso |
|---|---|---|
| POST | `/auth/register` | público |
| POST | `/auth/login` | público |
| GET | `/auth/me` | sesión |
| GET, PATCH | `/api/users/me` | sesión |
| POST | `/api/users/me/avatar` (multipart `file`) | sesión |
| GET | `/api/users`, `/api/users/all` | ADMIN |
| POST | `/api/users` | ADMIN |
| DELETE | `/api/users/{id}` | ADMIN |
| POST | `/api/users/{id}/restore` | ADMIN |

### Campañas

| Método | Ruta | Acceso |
|---|---|---|
| POST | `/api/campaigns` | sesión (quien la crea queda como OWNER) |
| GET | `/api/campaigns` (filtros `status`: `all`, `active` o `archived`; `name`) y `/api/campaigns/my` | sesión (solo las campañas de las que es miembro) |
| GET | `/api/campaigns/{id}` | miembro |
| PATCH | `/api/campaigns/{id}` | OWNER |
| DELETE | `/api/campaigns/{id}` | OWNER |
| POST | `/api/campaigns/join` (`{ "code": "…" }`) | sesión |
| GET | `/api/campaigns/{id}/members` | miembro |
| POST | `/api/campaigns/{id}/members` | OWNER |
| DELETE | `/api/campaigns/{id}/members/{userId}` | OWNER |
| POST | `/api/campaigns/{id}/transfer-owner` | OWNER |
| GET | `/api/campaigns/{id}/characters` | miembro |
| DELETE | `/api/campaigns/{id}/characters/{characterId}` | OWNER |
| POST | `/api/campaigns/{id}/image` (multipart `file`) | OWNER |
| GET | `/api/campaigns/{id}/homebrew` | miembro |
| POST, DELETE | `/api/campaigns/{id}/homebrew/{spells\|feats\|rules}/{itemId}` | OWNER |
| GET | `/api/campaigns/{id}/xp-logs` | miembro (paginado) |
| GET | `/api/campaigns/{id}/xp-logs/by-participant/{userId}` | miembro |
| POST | `/api/campaigns/{id}/xp-logs` | OWNER (el autor sale del token) |

### Personajes

| Método | Ruta | Acceso |
|---|---|---|
| POST | `/api/characters` | sesión (el dueño sale del token) |
| GET | `/api/characters` | sesión (solo los propios) |
| GET, PATCH, DELETE | `/api/characters/{id}` | dueño, o OWNER de una campaña que lo contiene |
| POST | `/api/characters/{id}/campaigns/{campaignId}` | miembro de la campaña y dueño del personaje, u OWNER |

### Conjuros

| Método | Ruta | Acceso |
|---|---|---|
| GET | `/api/magic/spells?q=&official=` | público. Sin sesión, o con `official=true`, devuelve solo los oficiales; con sesión agrega los propios |
| GET | `/api/magic/spells/{id}` | público (caseros: ver visibilidad) |
| GET | `/api/magic/spells/by-class/{classId}` | público. Devuelve el nivel por clase en `classLevels` |
| GET | `/api/magic/spells/by-class/{classId}/level/{level}` | público |
| GET | `/api/magic/spells/mine` | sesión |
| POST | `/api/magic/spells` | sesión. Lo que crea un ADMIN queda oficial |
| PUT, DELETE | `/api/magic/spells/{id}` | dueño o ADMIN |
| GET | `/api/magic/spell-classes` | público |
| POST | `/api/magic/spell-classes` | ADMIN |
| GET | `/api/magic/spell-schools`, `/{id}`, `/{id}/subschools` | público |

Las rutas heredadas `/api/magic/spells/{id}/campaigns/{campaignId}` y `/api/magic/spells/campaigns/{campaignId}/…` siguen disponibles y requieren sesión. El frontend usa las rutas `/homebrew` de campaña.

### Dotes

| Método | Ruta | Acceso |
|---|---|---|
| GET | `/api/feats?page=&size=&tipo=&tipos=&q=` | público. Paginado: 12 por defecto, máximo 50; `q` busca por nombre |
| GET | `/api/feats/{id}` | público (caseras: ver visibilidad) |
| GET | `/api/feats/mine` | sesión |
| POST | `/api/feats` | sesión. `official: true` solo lo puede usar un ADMIN |
| PUT, DELETE | `/api/feats/{id}` | dueño o ADMIN. Borrar una dote que es prerrequisito de otra devuelve `409` |

### Reglas

| Método | Ruta | Acceso |
|---|---|---|
| GET | `/api/rules` | público (solo oficiales) |
| GET | `/api/rules/{id}` | público (caseras: ver visibilidad) |
| GET | `/api/rules/mine` | sesión |
| POST | `/api/rules` | sesión (queda casera) |
| POST | `/api/rules/official` | ADMIN |
| PATCH, DELETE | `/api/rules/{id}` | dueño o ADMIN |

## Migraciones (Flyway)

### Convenciones

- Archivo `V<n>__descripcion_en_snake_case.sql`, con un número mayor que el último aplicado.
- **Nunca se edita una migración ya aplicada.** Cualquier cambio va en una migración nueva.
- Las migraciones son idempotentes cuando el cambio puede existir de antes: consultan `INFORMATION_SCHEMA` y ejecutan con `PREPARE`/`EXECUTE`.
- No se borran datos. Si hace falta normalizar, se corrige con `UPDATE` antes de agregar la restricción.

### V35–V44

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

### Historia y recuperación

El historial tiene un hueco en V18 y V19, y V29 fue modificada después de aplicarse en algunas bases. Si al arrancar Flyway informa un error de *checksum* o de versiones faltantes en una base local:

- **Si la base local tiene datos que querés conservar**, registrá el estado actual sin tocar datos:

  ```bash
  ./mvnw flyway:repair -Dflyway.url="$DB_URL" -Dflyway.user="$DB_USERNAME" -Dflyway.password="$DB_PASSWORD"
  ```

- **Si los datos locales no importan**, recreá la base desde cero. Esto **borra el volumen de MySQL local**:

  ```bash
  docker compose down -v
  docker compose up -d
  ```

Para ver el estado de las migraciones: `./mvnw flyway:info` con los mismos parámetros.
