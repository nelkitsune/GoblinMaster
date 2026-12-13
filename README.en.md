<div align="center">

# 🎲 Goblin Master · API

**The backend of an assistant for _Pathfinder_ game masters.**
Campaigns, characters, experience, and a compendium of spells, feats and rules, homebrew content included.

<a href="README.md">Español</a> · <b>English</b>

<br>

![Java](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.5.16-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)
![Spring Security](https://img.shields.io/badge/Spring_Security-JWT-6DB33F?style=for-the-badge&logo=springsecurity&logoColor=white)
![MySQL](https://img.shields.io/badge/MySQL-8.0-4479A1?style=for-the-badge&logo=mysql&logoColor=white)
![Flyway](https://img.shields.io/badge/Flyway-migrations-CC0200?style=for-the-badge&logo=flyway&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?style=for-the-badge&logo=docker&logoColor=white)
![Node.js](https://img.shields.io/badge/Node.js-images_(sharp)-5FA04E?style=for-the-badge&logo=nodedotjs&logoColor=white)

</div>

---

## ✨ What it does

| | |
|---|---|
| 🔐 **JWT authentication** | Sign-up, login and global roles (`USER` / `ADMIN`) |
| 🏰 **Campaigns** | Owner and players, invite code, cover image, active or archived campaigns |
| 🧙 **Characters** | PCs and NPCs linked to one or more campaigns |
| 🎲 **Dice** | Its own dice engine, general and campaign rolls, group rolls and secret game master rolls |
| 💰 **Treasury** | Character wallets and shared funds, physical coins per denomination, immutable history, hidden game master thefts and real time (SSE) |
| 📈 **Experience** | XP log per session and per participant |
| 📖 **Compendium** | Spells (by class and level), feats with prerequisites, and rules |
| 🛠️ **Homebrew** | Each user creates their own spells, feats and rules, and enables them in their campaigns |
| 🌐 **Bilingual** | Content and messages in Spanish and English, with the official Pathfinder content already imported |

The frontend lives in the **`globinMasterFront`** repository (Next.js) and consumes this API.

> Spanish is the default language. Send `Accept-Language: en` (or `?lang=en`) to get content and messages in English.

## 🏗️ Architecture

```mermaid
flowchart LR
    U([👤 User]) --> F[Next.js<br/>globinMasterFront]
    F -- "REST + JWT" --> A[Spring Boot API<br/>:8080]
    A -- "JPA / Hibernate" --> D[(MySQL 8.0<br/>:3307)]
    A -- "uploads (token)" --> I[image-service<br/>:3100]
    U -- "/media/..." --> I
    M[Flyway] -. "migrates on startup" .-> D
```

- Hibernate runs with `ddl-auto=validate`: **the schema is defined by Flyway only**, never by Hibernate.
- The code is organized **by feature**: each package has its own entity, repository, service, controller and DTOs.
- **Images:** processed and served by [`image-service/`](image-service/README.en.md), our own Node service (Fastify and sharp) that lives in this repository. Spring decides permissions and which entity has which image; the service validates, generates the WebP variants and serves them at `/media`. Design and measurements in [`docs/arquitectura.md`](docs/arquitectura.md#6-imágenes) (Spanish).

## 🚀 Getting started

> **Requirements:** JDK 21 and Docker with Docker Compose. You don't need to install Maven: the repository ships the wrapper (`./mvnw`, or `mvnw.cmd` on Windows). Image uploads also need `image-service` (Node 24): `cd image-service && cp .env.example .env && npm install && npm run dev`, with the same `IMAGE_SERVICE_TOKEN` and `IMAGE_URL_SIGNING_KEYS` as the backend's `.env`. Without it the app works, but uploads return 503.

**1. Set up the environment variables**

```bash
cp .env.example .env
```

The `.env` file is not versioned. Spring Boot reads it on startup and Docker Compose uses it too.

**2. Start MySQL.** It is exposed on host port **3307** so it doesn't clash with a local MySQL:

```bash
docker compose up -d
```

**3. Run the API.** Flyway applies any pending migrations on startup:

```bash
./mvnw spring-boot:run
```

✅ The API is available at **http://localhost:8080**.

<details>
<summary><b>⚙️ Environment variables</b></summary>

<br>

| Variable | Required | Purpose | Default |
|---|:---:|---|---|
| `DB_URL` | | MySQL JDBC URL | `jdbc:mysql://localhost:3307/goblinmaster?...` |
| `DB_USERNAME` | ✅ | Database user (Docker Compose creates it too) | — |
| `DB_PASSWORD` | ✅ | That user's password | — |
| `MYSQL_ROOT_PASSWORD` | ✅ Docker | Container root password | — |
| `MYSQL_DATABASE` | | Database created by the container | `goblinmaster` |
| `JWT_SECRET` | ✅ | Token signing key: at least 32 bytes, plain text or Base64 | — |
| `JWT_EXPIRATION_MS` | | Token lifetime | `3600000` (1 hour) |
| `IMAGE_SERVICE_URL` | | Internal URL of `image-service` | `http://localhost:3100` |
| `IMAGE_SERVICE_TOKEN` | ✅ | Token Spring uses to call the service's `/internal/*` (32+ characters; the same in both) | — |
| `IMAGE_URL_SIGNING_KEYS` | ✅ | Keys for the signed character URLs, `kid:secret[,kid:secret]` (the same in both) | — |
| `IMAGE_ORPHAN_SWEEP_ENABLED` | | The sweep deletes from the service the files the database doesn't know. Only with a service used by that database alone | `false` |
| `CORS_ALLOWED_ORIGINS` | | Public frontend origin (comma-separated if more than one). Also required in production: behind the Next proxy, the backend receives the browser's `Origin` | `http://localhost:3000` |
| `SERVER_PORT` | | HTTP port | `8080` |
| `JPA_SHOW_SQL` | | Log the generated SQL | `false` |
| `AUTH_COOKIE_SECURE` | | Marks the session cookies as `Secure`. Set it to `true` in production (HTTPS) | `false` |
| `RATE_LIMIT_LOGIN_PER_IP` | | Logins per IP every 10 minutes | `30` |
| `RATE_LIMIT_LOGIN_FAILURES_PER_EMAIL` | | Failed logins per email every 15 minutes | `5` |
| `RATE_LIMIT_REGISTER_PER_IP` | | Sign-ups per IP per hour | `10` |
| `RATE_LIMIT_DICE_PER_MINUTE` | | Dice rolls per IP per minute | `120` |
| `LEGAL_TERMS_VERSION` | | Version of the Terms and the Privacy Policy stored at sign-up. It must match the date in the front's `content/legal/es/` | `2026-12-12` |

✅ required · 🖼️ only for image uploads

No secret has a default value in `application.properties`. If a required one is missing, the app does not start.

</details>

<details>
<summary><b>👑 Creating the first admin</b></summary>

<br>

No endpoint grants the `ADMIN` role, on purpose: sign-up always creates `USER` accounts. For the first admin:

1. Register the user with `POST /auth/register` (with `acceptTerms: true`).
2. Promote it in the database, for example from MySQL Workbench connected to `127.0.0.1:3307`:

   ```sql
   UPDATE users SET role = 'ADMIN' WHERE email = 'admin@example.com';
   ```

3. Log in again: the previous token still carries the `USER` role.

</details>

## 🧪 Build and tests

```bash
./mvnw test                     # unit tests (*Test), no database needed
./mvnw verify                   # unit + integration (*IT) + JaCoCo coverage; needs Docker
./mvnw -DskipTests package      # just the .jar
java -jar target/goblinmaster-0.0.1-SNAPSHOT.jar
```

Integration tests start an empty MySQL 8.0 with Testcontainers and apply every migration, so they use neither the development database nor `.env`. Coverage ends up in `target/site/jacoco-merged/`. The test matrix and results are in [`docs/testing.md`](docs/testing.md) (Spanish).

## 🚢 Production

> Not deployed yet. The legal documents must be completed and reviewed before going public.

- **Image:** multi-stage `Dockerfile` (builds with JDK 21, runs on JRE 21 as an unprivileged user).
- **`prod` profile** (`SPRING_PROFILES_ACTIVE=prod`, `application-prod.properties`):
  - `Secure` cookies, JSON (ECS) logs and proxy headers (`forward-headers-strategy=native`);
  - graceful shutdown, no details in error responses;
  - `DB_URL` and `CORS_ALLOWED_ORIGINS` are required.
- **Actuator:** only `/actuator/health` (with `liveness` and `readiness`), without details. It is not reachable from outside: Caddy only exposes the front.
- **Example deployment** in `deploy/`: `docker-compose.prod.yml` with Caddy (automatic HTTPS), front, backend, MySQL with mandatory TLS and the image service with its volume (Caddy forwards `/media` to it; `/internal` isn't exposed); `backup.sh` and `restore.sh` back up and restore both the database and the images.
- **Checking the images** after a restore: `docker compose run --rm api --check-images --exit-after-check`.
- **Treasury real time (SSE):** the stream responds with `Cache-Control: no-transform` and `X-Accel-Buffering: no`, so no proxy compresses it or holds back events. Connections live in memory: run a single backend instance (or add a shared channel).
- **Ads (Google AdSense):** the front is ready and switched off. They are turned on with `ADSENSE_CLIENT` and the ad unit IDs in `deploy/.env.production`, rebuilding the web image.
- **Importing the official content in production:** `docker compose run --rm api --import-official --exit-after-import`.

Full guide (HTTPS, secrets, migrations, updates, rollback, monitoring, logs and backups): [`docs/despliegue.md`](docs/despliegue.md) (Spanish). All variables: [`docs/variables-entorno.md`](docs/variables-entorno.md) (Spanish).

## 📁 Project structure

```
src/main/java/ar/utn/tup/goblinmaster
├── auth/           sign-up, login, /auth/me and the JWT filter
├── users/          own profile, avatar and user administration
├── campaigns/      campaigns, members, invites, image and enabled homebrew
│   ├── CampaignAccessService   shared member and owner checks
│   ├── encounter/  each campaign's last initiative-tracker combat
│   └── xplog/      per-session experience logs
├── dice/           dice rolls: engine (engine/), general and campaign history
├── treasury/       treasury: wallets, transactions, permissions (TreasuryAccess),
│   ├── money/      coin arithmetic in plain Java (change, exchanges, decimals)
│   └── stream/     real time with SSE
├── characters/     characters (PCs and NPCs) and their campaign links
│   └── sheet/      the sheet as seen from a campaign: custom attributes and notes with visibility
├── magic/          spells, caster classes, schools and subschools
├── feats/          feats, types and prerequisites (groups and conditions)
├── rules/          official and homebrew rules
├── config/         security and CORS
└── common/         errors (GlobalExceptionHandler, ApiError), images (image service
                    client, signed URLs, sweep and check),
                    i18n (language and messages) and seed (official content importer)

image-service/      image service in Node (Fastify + sharp), with its own README
```

## 🗃️ Data model

```mermaid
erDiagram
    users ||--o{ campaign_members : "joins"
    campaigns ||--o{ campaign_members : "has"
    users ||--o{ characters : "owns"
    characters ||--o{ campaign_characters : "joins"
    campaigns ||--o{ campaign_characters : "includes"
    campaigns ||--o{ session_xp_log : "logs"
    spell_schools ||--o{ spells : "classifies"
    spells ||--o{ spell_class_levels : "level per class"
    feats ||--o{ prereq_groups : "requires"
    prereq_groups ||--o{ prereq_conditions : "contains"
    spells ||--o{ spell_translations : "texts per language"
    feats ||--o{ feat_translations : "texts per language"
    rules ||--o{ rule_translations : "texts per language"
    campaigns }o--o{ spells : "campaign_spells"
    campaigns }o--o{ feats : "campaign_feats"
    campaigns }o--o{ rules : "campaign_rules"
    campaign_characters ||--o| wallets : "PC wallet"
    campaigns ||--o{ wallets : "shared funds"
    wallets ||--o{ wallet_movement_entries : "entries"
    wallet_movements ||--|{ wallet_movement_entries : "affects"
    wallet_movements ||--o| wallet_movement_reveals : "revealed"
```

- **users** has a global role, `USER` or `ADMIN`, and a unique shareable `user_code`.
- **campaign_members** assigns the `OWNER` or `PLAYER` role. Each campaign has **exactly one `OWNER`**, enforced by a unique index.
- **Feat prerequisites:** all conditions within a group are required; meeting any one group is enough.
- **Official or homebrew:** a spell, feat or rule is *official* when it has no owner (`owner_user_id` is null) and *homebrew* when it does. Campaigns enable homebrew through the `campaign_spells`, `campaign_feats` and `campaign_rules` tables.

## 🌐 Languages and official content

The API answers in **Spanish or English**. The language is resolved per request (`LangParamLocaleResolver`), in this order:

1. the `?lang=es|en` parameter;
2. the `Accept-Language` header;
3. `es` by default.

**Translatable content.** Spell, feat and rule texts live in `spell_translations`, `feat_translations` and `rule_translations`, with one row per language (`locale` = `es` or `en`). The base table keeps only what doesn't depend on the language. The small catalogs (schools, subschools and classes) use `name_es` and `name_en` columns.

- If the requested language is missing, the other one is used. The choice is made **field by field**: a Spanish spell without a translated `duration` shows the English duration.
- Responses add `contentLocale` (the language of the row used), `availableLocales` and `alternateName` (the name in the other language).
- To create or edit, send `translations: { "es": {…}, "en": {…} }`, with at least one language that has a name. `GET /{id}/translations` returns both rows for the form.
- The `q` search matches names in either language.

**Messages.** Validation and business errors come from `messages.properties` (es) and `messages_en.properties`. Each user stores their preferred language in `users.locale` (`PATCH /api/users/me/preferences`).

<details>
<summary><b>📥 Importing the official content</b></summary>

<br>

The official content comes from two Foundry VTT projects: the **PF1 system** (English text) and the **pf1e-es** module (Spanish translation). Both are GPLv3, and the game text is OGL; the credits are in `src/main/resources/seed/ATTRIBUTION.md`, with the OGL section 15 notice of every book used (generated by `tools/content-import/build_section15.py`; the same list is published at `/legal/licencias`).

For now, only entries **that already have a Spanish translation** are imported: 1683 spells, 227 feats and 151 rules (one per section of the rulebook).

1. `tools/content-import/import_foundry.py` downloads both sources at pinned commits, joins the entries by their Foundry `_id` and generates `src/main/resources/seed/official-content.json.gz`. The generated file is already in the repository: you only need this step to refresh it. See `tools/content-import/README.en.md`.
2. The backend loads it with:

   ```bash
   ./mvnw spring-boot:run -Dspring-boot.run.arguments="--import-official --server.port=8081"
   ```

   It upserts by `external_id`, so it can run several times without duplicating anything (~25 s). Port 8081 avoids clashing with a backend already running on 8080. Stop the process once the log says it finished.

</details>

## 🔐 Security and roles

```mermaid
sequenceDiagram
    participant C as Client
    participant A as API
    participant DB as MySQL
    C->>A: POST /auth/login
    A->>DB: check credentials
    A-->>C: { user } + cookies gm_session (HttpOnly), gm_auth and XSRF-TOKEN
    C->>A: GET /api/... (gm_session cookie)
    C->>A: POST/PUT/PATCH/DELETE (cookie + X-XSRF-TOKEN header)
    A->>DB: read user role, status and token_version
    A-->>C: 200 · 401 no valid session · 403 not allowed or missing CSRF
```

- **Cookie session.** The JWT travels in the `gm_session` cookie (`HttpOnly`, `SameSite=Lax`, `Secure` with `AUTH_COOKIE_SECURE=true`), so browser JavaScript cannot read it. `gm_auth=1` only tells the front end that a session exists. For Postman and the tests, `Authorization: Bearer <token>` still works: copy the token from the cookie.
- **CSRF.** With the session cookie, every write needs the `X-XSRF-TOKEN` header carrying the value of the `XSRF-TOKEN` cookie (double-submit pattern). Bearer requests don't need it.
- **Revocation.** The JWT carries `tv` (`users.token_version`). `POST /auth/logout` and account deletion increment it, which logs the user out on every device.
- **Rate limiting.** Login and sign-up answer `429` with `Retry-After` when the per-IP or per-email limit is exceeded (in memory; with several instances it would have to move to Redis). The IP comes from `X-Forwarded-For`, so the back end must not be exposed directly to the Internet.

- **Security headers.** Every response carries `Content-Security-Policy: default-src 'none'; frame-ancestors 'none'`, `X-Content-Type-Options`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, `Permissions-Policy` and `Cache-Control: no-store`; HSTS on responses over https.
- **CORS.** Only the origins in `CORS_ALLOWED_ORIGINS` are accepted. A write with any other `Origin` gets `403`.

The full report (database, headers, dependencies and threat matrix) is in [`docs/seguridad.md`](docs/seguridad.md) (Spanish).

**Legal:** the drafts of the terms, privacy, cookies, intellectual property (Paizo, OGL, licenses), community guidelines and account deletion documents live in the front (`content/legal/es/`, published at `/legal`).

- **The role is read from the database on every request**, not from the token. A deactivated user loses access even if their token is still valid.
- Login always answers "Invalid credentials", so it never reveals whether an email exists.

| Role | Scope | Can |
|---|---|---|
| `ADMIN` | global | Create official content and manage users |
| `USER` | global | Everything else |
| `OWNER` | campaign | Edit the campaign, manage players, log XP and enable homebrew |
| `PLAYER` | campaign | View the campaign, create and edit their own PCs, and write notes (personal, for the whole table, players only, or with the GM) |

Homebrew content is visible only to its author and to members of a campaign where it is enabled. Anyone else gets a `404`.

<details>
<summary><b>⚠️ Error format</b></summary>

<br>

Every error response uses the same body. `message` and `fieldErrors` come in the request's language:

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

| Situation | Code |
|---|:---:|
| Validation | `400` |
| Not authenticated | `401` |
| Not allowed | `403` |
| Not found | `404` |
| Conflict (duplicate or in use) | `409` |
| File too large (over 5 MB) | `413` |
| Unexpected error (details only in the log) | `500` |

</details>

## 📡 Endpoints

🌐 public · 🔑 signed in · 👥 campaign member · 🏰 OWNER · 👑 ADMIN

<details>
<summary><b>Authentication and users</b></summary>

<br>

| Method | Path | Access |
|---|---|---|
| `POST` | `/auth/register` | 🌐 `{username, email, password, acceptTerms}`: without `acceptTerms: true` it returns 400. Stores the accepted version and the date |
| `POST` | `/auth/login` | 🌐 |
| `POST` | `/auth/logout` (logs out on every device and clears the cookies) | 🌐 |
| `GET` | `/auth/me` | 🔑 |
| `GET` `PATCH` | `/api/users/me` | 🔑 |
| `DELETE` | `/api/users/me` (`{ "password": "…" }`): deletes your own account, see below | 🔑 |
| `POST` | `/api/users/me/avatar` (multipart `file`) | 🔑 |
| `PATCH` | `/api/users/me/preferences` (`{ "locale": "es" \| "en" }`) | 🔑 |
| `GET` | `/api/users`, `/api/users/all` | 👑 |
| `POST` | `/api/users` | 👑 |
| `DELETE` | `/api/users/{id}` | 👑 |
| `POST` | `/api/users/{id}/restore` (not for accounts deleted by their owner) | 👑 |

**Account deletion.** Campaigns the user runs pass to the longest-standing player, or are archived if they have no players. Their homebrew is deleted, including from campaigns. Their characters stay as the GM's NPCs, and those in no campaign are soft-deleted. Their personal notes are deleted; the rest stay without an author. The user row is anonymized (`deleted-<id>@invalid`, `usuario-eliminado-<id>`), deactivated, and loses its avatar (deleted from the image service).

</details>

<details>
<summary><b>Campaigns</b></summary>

<br>

| Method | Path | Access |
|---|---|---|
| `POST` | `/api/campaigns` | 🔑 the creator becomes OWNER |
| `GET` | `/api/campaigns` (filters `status`: `all`, `active` or `archived`; `name`) and `/api/campaigns/my` | 🔑 only campaigns the user belongs to |
| `GET` | `/api/campaigns/recent?limit=` (1 to 20, 4 by default): the ones the user opened last, with `lastOpenedAt` | 🔑 |
| `POST` | `/api/campaigns/{id}/opened`: records that the user opened it (204; also works when archived) | 👥 |
| `GET` `PUT` `DELETE` | `/api/campaigns/{id}/encounter`: the initiative tracker's last combat (one per campaign). `GET` returns 204 if there is none; `PUT` replaces the combat and requires the `version` that was loaded (409 if another device changed it); `DELETE` is "start over". When the campaign is archived it is read-only | 🏰 |
| `GET` | `/api/campaigns/{id}` | 👥 |
| `PATCH` `DELETE` | `/api/campaigns/{id}` | 🏰 |
| `POST` | `/api/campaigns/join` (`{ "code": "…" }`) | 🔑 |
| `GET` | `/api/campaigns/{id}/members` (the email only shows on your own row) | 👥 |
| `POST` | `/api/campaigns/{id}/members` (`{ "userCode": "USR-…" }`) | 🏰 |
| `POST` | `/api/campaigns/{id}/leave` (the GM has to hand it over first) | 👥 |
| `POST` | `/api/campaigns/{id}/join-code` (new code; the old one stops working) | 🏰 |
| `DELETE` | `/api/campaigns/{id}/members/{userId}` | 🏰 |
| `POST` | `/api/campaigns/{id}/transfer-owner` | 🏰 |
| `GET` | `/api/campaigns/{id}/characters` | 👥 |
| `DELETE` | `/api/campaigns/{id}/characters/{characterId}` | 🏰 |
| `GET` | `/api/campaigns/{id}/characters/{characterId}`: the sheet as seen from the campaign (data, the attributes the requester can see, and permissions: `canEdit`, `viewerIsDm`, `readOnly`). A hidden NPC answers 404 to players | 👥 |
| `PATCH` | `/api/campaigns/{id}/characters/{characterId}/visibility` `{visibleToPlayers}`: show or hide an NPC from players | 🏰 |
| `POST` `PATCH` `DELETE` | `/api/campaigns/{id}/characters/{characterId}/attributes[/{attributeId}]`: attributes `{name, value, valueType: TEXT\|NUMBER\|BOOLEAN, displayOrder, dmOnly}`. Public ones belong to the character and show up in all its campaigns; `dmOnly` ones belong to this campaign and only the GM sees and edits them | whoever can edit the character; `dmOnly`: 🏰 |
| `GET` `POST` `PATCH` `DELETE` | `/api/campaigns/{id}/characters/{characterId}/notes[/{noteId}]`: notes `{title, content, visibility}`. The list only has the ones the user can read (see below). Their author edits them; the GM can also delete the ones they read | 👥 |
| `POST` | `/api/campaigns/{id}/image` (multipart `file`) | 🏰 |
| `GET` | `/api/campaigns/{id}/homebrew` | 👥 |
| `POST` `DELETE` | `/api/campaigns/{id}/homebrew/{spells\|feats\|rules}/{itemId}` | 🏰 |
| `GET` | `/api/campaigns/{id}/xp-logs` | 👥 paginated |
| `GET` | `/api/campaigns/{id}/xp-logs/by-participant/{userId}` | 👥 |
| `POST` | `/api/campaigns/{id}/xp-logs` | 🏰 the author comes from the token |

**Archived campaigns** are read-only. Writes (members, characters, XP, homebrew, cover, edits) answer `409` until the GM reactivates the campaign with `PATCH { "active": true }`.

</details>

<details>
<summary><b>Dice rolls</b></summary>

<br>

The backend computes every roll with its own parser (no `eval`) and `SecureRandom`. Formula: dice and numbers with `+` or `-` (`1d20+5`, `2d6+1d4-1`), with optional `kh`/`kl` (`2d20kh1`, `4d6kl1`). Limits: 100 characters, 20 terms, 200 dice, 2 to 1000 sides. Every roll accepts named modifiers `{label, value}`. Details in [`docs/arquitectura.md`](docs/arquitectura.md#3-tiradas) (Spanish).

**Reform Stage 5 (integration):** the invite code (`joinCode`) is only sent to the GM; transferring an archived campaign returns `409`; an unsupported `Content-Type` returns `415`, an impossible `Accept` `406`, and a malformed upload, an unknown `sort` or a violated CHECK, `400` (previously `500`). The permission matrix is in [`docs/arquitectura.md`](docs/arquitectura.md#5-matriz-de-permisos) (Spanish).

| Method | Path | Access |
|---|---|---|
| `POST` | `/api/dice/roll` `{formula, modifiers, label}`: with a session it saves a general roll (201); without one it only responds (200, `id` null). Per-IP limit (`RATE_LIMIT_DICE_PER_MINUTE`) | 🌐 |
| `GET` `DELETE` | `/api/dice/rolls?limit&before`: my general history / clear it | 🔑 |
| `POST` | `/api/campaigns/{id}/rolls` `{formula, modifiers, label, characterId?, visibility: PUBLIC\|SECRET, inCombat}`. A player only rolls public rolls and with their own PC; `SECRET` belongs to the game master | 👥 |
| `POST` | `/api/campaigns/{id}/rolls/group` `{formula, label, attributeName?, visibility, inCombat, modifiers, targets[1..30]{characterId?\|name?, modifiers}}`: formula + each sheet's numeric attribute + modifiers for everyone and per target. `dmOnly` attributes only count in a secret roll | 🏰 |
| `GET` | `/api/campaigns/{id}/rolls?limit&before&filter=all\|public\|secret\|mine` and `/rolls/{rollId}`. Secret rolls never reach a player (they're filtered in the query; by id they return 404) and hidden NPCs come back anonymous (`hiddenCharacter`) | 👥 (`secret`: 🏰) |

With the campaign archived, the history can be read but nobody can roll (409).

</details>

<details>
<summary><b>Treasury</b></summary>

<br>

Wallets per character (one per character–campaign link) and shared funds (the party fund, a chest, a debt). Coins are stored **physically by denomination** (pp, gp, sp, cp): 15 gp stay 15 gp and are never normalized upward. An amount with decimals goes down to smaller coins (175.5 gp = 175 gp and 5 sp), and a payment without exact change is made with change. Everything uses integers (`BIGINT`), never `float`. The history is immutable: a mistake is undone with a correction.

- **Visibility:** the game master sees everything. A player sees their own wallets, the balances others set to `PARTY` (without their history) and `PARTY` funds. A hidden NPC shows up anonymously.
- **Integrity:** each operation locks its wallets (`SELECT … FOR UPDATE`, in id order) under `READ_COMMITTED`. The **`Idempotency-Key`** header is required for operations: the same key with the same request returns the original transaction (200), and with a different request it gives 409.
- **Game master thefts** (`THEFT`): if the player doesn't notice (Perception < DC, or no roll), the transaction stays hidden from players until the game master reveals it. The balance drops anyway.
- **Real time (SSE):** each change is announced after the commit, only with the ids each person can see. A hidden theft only announces the balance change. Properties: `app.treasury.stream.timeout-ms` (15 min), `max-per-user` (5) and `heartbeat-ms` (25 s). Connections live in memory: several instances would need a shared channel.

Design and guarantees in [`docs/arquitectura.md`](docs/arquitectura.md#4-tesorería) (Spanish).

| Method | Path (under `/api/campaigns/{id}/treasury`) | Access |
|---|---|---|
| `GET` | `/`: summary (visible wallets, funds, transfer targets, total) | 👥 |
| `PATCH` | `/settings` `{playersCanTransfer}`: transfers between players | 🏰 |
| `GET` | `/wallets/{walletId}` | 👥 (if they see the balance) |
| `PATCH` | `/wallets/{walletId}/visibility` `{visibility: PRIVATE\|PARTY}` | the PC's owner or 🏰 |
| `POST` `PATCH` | `/wallets`, `/wallets/{walletId}` `{name, description, visibility, playersCanDeposit, playersCanWithdraw}`: shared funds | 🏰 |
| `POST` | `/wallets/{walletId}/archive`, `/restore` | 🏰 |
| `POST` | `/movements` `{type, sourceWalletId?, targetWalletId?, coins{pt,po,pp,pc}, exchangeFrom?, exchangeTo?, exchangeAmount?, description?, perception?{dc,result}}` with `Idempotency-Key`. Types: `DEPOSIT`, `WITHDRAWAL`, `TRANSFER`, `EXCHANGE`; `ADJUSTMENT` and `THEFT` are game master only | 👥 |
| `POST` | `/movements/preview`: the same calculation and permissions, without saving (for a theft, whether the player notices) | 👥 |
| `POST` | `/movements/{movementId}/correct` `{description?}` with `Idempotency-Key`: undoes it by value, only once | 🏰 |
| `POST` | `/movements/{movementId}/reveal`: shows a hidden theft and its correction to players | 🏰 |
| `GET` | `/movements?walletId&characterId&type&from&to&before&limit`: history, newest first; hidden transactions are filtered in the query | 👥 |
| `GET` | `/stream`: SSE events `ready`, `movement`, `reveal`, `wallet` and `settings` with `{walletIds, movementId}` | 👥 |

An archived campaign can be read but not operated on (409). The wallet of a character removed from the campaign is frozen; if they come back, they get the same one.

</details>

<details>
<summary><b>Characters</b></summary>

<br>

| Method | Path | Access |
|---|---|---|
| `POST` | `/api/characters` | 🔑 the owner comes from the token |
| `GET` | `/api/characters` | 🔑 own characters only |
| `GET` `PATCH` `DELETE` | `/api/characters/{id}` | creator or assigned player. The OWNER of a campaign that contains it can read it (even if archived) and edit it only while the campaign is active; they can't delete the whole character: they remove it from their campaign (`403` `error.character.deleteForbidden`) |
| `POST` | `/api/characters/{id}/campaigns/{campaignId}` | campaign member who owns the character, or OWNER. Only the OWNER adds an NPC, and it starts hidden from players |
| `POST` | `/api/characters/{id}/image` (multipart `file`): the character's image | whoever can edit it |

Characters keep an optional sheet (race, class, level, affiliation, location, description, additional information and image) that applies in all their campaigns. A PC's player edits its sheet but doesn't reassign it or turn it into an NPC: that's up to whoever created it or the GM.

**Note visibility** (a note belongs to a character within a campaign):

| `visibility` | Written by | Read by |
|---|---|---|
| `DM_PRIVATE` | the GM | the GM only |
| `SHARED` | anyone | the whole table |
| `PERSONAL` | a player | its author only (not the GM) |
| `PLAYERS` | a player | the players (not the GM) |
| `PLAYER_DM` | anyone | the author, the GM and the character's player; not the other players. The GM can only use it if the character has a player in the campaign |

</details>

<details>
<summary><b>Spells</b></summary>

<br>

| Method | Path | Access |
|---|---|---|
| `GET` | `/api/magic/spells?q=&official=&limit=` | 🌐 signed out, or with `official=true`, returns official spells only; signed in, it adds the user's own. With `limit` (1 to 200) it returns at most that many, names starting with `q` first. The `X-Total-Count` header always carries the total |
| `GET` | `/api/magic/spells/{id}` | 🌐 (homebrew follows the visibility rules) |
| `GET` | `/api/magic/spells/by-class/{classId}` | 🌐 includes the per-class level in `classLevels` |
| `GET` | `/api/magic/spells/by-class/{classId}/level/{level}` | 🌐 |
| `GET` | `/api/magic/spells/mine` | 🔑 |
| `POST` | `/api/magic/spells` | 🔑 spells created by an ADMIN are official |
| `PUT` `DELETE` | `/api/magic/spells/{id}` | owner or 👑 |
| `GET` | `/api/magic/spells/{id}/translations` | owner or 👑 |
| `GET` | `/api/magic/spell-classes` | 🌐 |
| `POST` | `/api/magic/spell-classes` | 👑 |
| `GET` | `/api/magic/spell-schools`, `/{id}`, `/{id}/subschools` | 🌐 |

The legacy routes `/api/magic/spells/{id}/campaigns/{campaignId}` and `/api/magic/spells/campaigns/{campaignId}/…` are still available and require a session. The frontend uses the campaign `/homebrew` routes.

</details>

<details>
<summary><b>Feats</b></summary>

<br>

| Method | Path | Access |
|---|---|---|
| `GET` | `/api/feats?page=&size=&tipo=&tipos=&q=` | 🌐 paginated: 12 by default, 50 max; `q` searches by name |
| `GET` | `/api/feats/{id}` | 🌐 (homebrew follows the visibility rules) |
| `GET` | `/api/feats/mine` | 🔑 |
| `POST` | `/api/feats` | 🔑 only an ADMIN can use `official: true` |
| `PUT` `DELETE` | `/api/feats/{id}` | owner or 👑. Deleting a feat that is another feat's prerequisite returns `409` |
| `GET` | `/api/feats/{id}/translations` | owner or 👑 |

</details>

<details>
<summary><b>Rules</b></summary>

<br>

| Method | Path | Access |
|---|---|---|
| `GET` | `/api/rules` | 🌐 official only |
| `GET` | `/api/rules/{id}` | 🌐 (homebrew follows the visibility rules) |
| `GET` | `/api/rules/mine` | 🔑 |
| `POST` | `/api/rules` | 🔑 created as homebrew |
| `POST` | `/api/rules/official` | 👑 |
| `PATCH` `DELETE` | `/api/rules/{id}` | owner or 👑 |
| `GET` | `/api/rules/{id}/translations` | owner or 👑 |

</details>

## 🧬 Migrations (Flyway)

- Files are named `V<n>__description_in_snake_case.sql`, with a number higher than the last one applied.
- **An applied migration is never edited.** Every change goes into a new migration.
- They are idempotent when the change might already exist: they query `INFORMATION_SCHEMA` and run through `PREPARE`/`EXECUTE`.
- No data is deleted. When data needs normalizing, an `UPDATE` fixes it before the constraint is added.

<details>
<summary><b>What changed from V35 to V44</b></summary>

<br>

| Version | Change |
|---|---|
| V35 | Adds the `spells.summary` column, which the entity already used but didn't exist (it broke startup on a fresh database) |
| V36 | Adds `characters.created_by_user_id` with its backfill and FK |
| V37 | Drops duplicate indexes on `campaign_members`, `campaigns` and the homebrew tables |
| V38 | Widens `campaigns.image_url` (500), `game_system` and `setting` (120); `updated_at` becomes `TIMESTAMP(6)` |
| V39 | `users.user_code`: fills nulls and duplicates, then makes it NOT NULL and unique |
| V40 | `ON DELETE CASCADE` from spells and feats to their dependent tables |
| V41 | Syncs `campaigns.owner_id` with the OWNER member and enforces a single OWNER per campaign |
| V42 | `feats.original_name` becomes unique per owner, so a homebrew feat can share an official feat's name |
| V43 | Indexes for frequent queries: spells by class and level, feats by type and name, characters by user |
| V44 | CHECK constraints (spell level 0–9, max HP ≥ 0, XP ≥ 0) and unique prerequisite groups. Each one is added only if existing data satisfies it |

</details>

<details>
<summary><b>What changed from V45 to V57 (languages, session, constraints, terms, recents, combat, sheets, rolls and FKs)</b></summary>

<br>

| Version | Change |
|---|---|
| V45 | Creates `spell_translations`, `feat_translations` and `rule_translations`, plus a unique `external_id` on spells, feats and rules. Copies the existing texts to `es` rows; `original_name` becomes an `en` row |
| V46 | Drops from the base tables the text columns that moved to the translations, including `feats.original_name` |
| V47 | Schools, subschools and classes: `name` becomes `name_es`, `name_en` is added, and subschools get a `code` |
| V48 | Adds `GENERAL` to the feat types |
| V49 | `users.locale` (`es` by default) |
| V50 | `users.token_version` (session revocation), `users.created_at` and `users.deleted_at` (account deletion) |
| V51 | CHECK constraints: base initiative between -100 and 100, XP per session up to 10,000,000 and `token_version` ≥ 0 |
| V52 | `users.terms_accepted_at` and `users.terms_version`: record of the acceptance of the Terms and the Privacy Policy at sign-up |
| V53 | `campaign_members.last_opened_at` (nullable) and index `(user_id, last_opened_at)`: the dashboard's "recent campaigns". It belongs to the member: it doesn't touch `campaigns.updated_at` |
| V54 | `campaign_encounters` (one per campaign, with `round_number` and `version` for concurrency control) and `campaign_encounter_combatants` (position, optional character, HP, initiative, turn and defeated, with range CHECKs). Stores each campaign's last combat; the campaign-less combat is not stored in the backend |
| V55 | Sheet in `characters` (image, description, race, class, level 0–100, affiliation, location, additional information, `updated_at`), `campaign_characters.visible_to_players` (existing links stay visible; new NPCs start hidden), `character_attributes` (NULL `campaign_id` = the character's own; `dm_only` ones require a campaign) and `character_notes` (per campaign and character, with `visibility` and an author that becomes NULL on account deletion) |
| V56 | `dice_rolls` (the operation: optional campaign, author that becomes NULL on account deletion, `kind` SINGLE/GROUP, `visibility` PERSONAL/PUBLIC/SECRET, situation, base formula, attribute and combat round; CHECK: no campaign ⇔ PERSONAL) and `dice_roll_results` (one result per target, with a copied name, full formula, total and JSON breakdown) |
| V57 | The FKs `fk_ca_campaign`, `fk_cn_campaign` and `fk_dr_campaign` (from V55 and V56) go from `CASCADE` to `NO ACTION`, like the rest on the campaign side: campaigns are archived, and a manual `DELETE` must fail. It doesn't touch any rows |

</details>

<details>
<summary><b>What changed in V58 and V59 (treasury)</b></summary>

<br>

| Version | Change |
|---|---|
| V58 | `wallets` (a character's, hanging from `campaign_characters`, or an entity's; balance per denomination, visibility, deposit and withdrawal permissions), `wallet_movements` (immutable header, with an `idempotency_key` unique per author and a request hash), `wallet_movement_entries` (one entry per wallet, with the change and the resulting balance) and `treasury_settings`. Everything `BIGINT`, with CHECKs on balances, amounts and the shape of each type. No triggers: the app user can't create them with the binlog on |
| V59 | Type `THEFT`; columns `concealed`, `theft_dc`, `theft_perception` and `theft_noticed`, with their CHECKs; table `wallet_movement_reveals` (revealing a theft adds a row, it doesn't edit the transaction) |

</details>

<details>
<summary><b>What changes from V60 to V62 (own images and Cloudinary removal)</b></summary>

<br>

| Version | Change |
|---|---|
| V60 | `images` (UUID, category, visibility `PUBLIC`/`SIGNED`, status `PENDING`/`ACTIVE`/`DELETE_PENDING`/`DELETED`, dimensions and bytes; rows are never deleted) and one `UNIQUE` FK per entity: `users.avatar_image_id`, `campaigns.image_id`, `characters.image_id`. The Cloudinary columns remain: without an own image, the response returns the old URL |
| V61 | `image_migrations`: one row per Cloudinary URL, with the new image, the status (`PENDING` → `DOWNLOADED` → `STORED` → `VERIFIED` → `COMPLETED`, or `FAILED`/`SUPERSEDED`), the attempts, the last error and the measured bytes. Undoing a row means setting the entity's FK to `NULL` |
| V62 | Cloudinary removal: drops `users.avatar_url`/`avatar_public_id` and `image_url`/`image_public_id` from `campaigns` and `characters`. It first fails if any entity is still unmigrated, and copies every missing old URL into `image_migrations` (as `SUPERSEDED`). `image_migrations` stays as the record of the Cloudinary files, which are not deleted |

</details>

<details>
<summary><b>🩹 Recovering from checksum errors</b></summary>

<br>

The history has a gap at V18 and V19, and V29 was modified after being applied on some databases. If Flyway reports a *checksum* error or missing versions on a local database at startup:

- **If the local database has data you want to keep**, record the current state without touching the data:

  ```bash
  ./mvnw flyway:repair -Dflyway.url="$DB_URL" -Dflyway.user="$DB_USERNAME" -Dflyway.password="$DB_PASSWORD"
  ```

- **If the local data doesn't matter**, recreate the database from scratch. ⚠️ This **deletes the local MySQL volume**:

  ```bash
  docker compose down -v
  docker compose up -d
  ```

To check migration status: `./mvnw flyway:info` with the same parameters.

</details>

---

<div align="center">
<sub>Made with ☕ and 🎲 for Pathfinder game masters.</sub>
</div>
