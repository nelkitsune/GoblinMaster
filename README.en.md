<div align="center">

# 🎲 Goblin Master · API

**The backend of an assistant for _Pathfinder_ game masters.**
Campaigns, characters, experience, and a compendium of spells, feats and rules, homebrew content included.

<a href="README.md">Español</a> · <b>English</b>

<br>

![Java](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.5.6-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)
![Spring Security](https://img.shields.io/badge/Spring_Security-JWT-6DB33F?style=for-the-badge&logo=springsecurity&logoColor=white)
![MySQL](https://img.shields.io/badge/MySQL-8.0-4479A1?style=for-the-badge&logo=mysql&logoColor=white)
![Flyway](https://img.shields.io/badge/Flyway-migrations-CC0200?style=for-the-badge&logo=flyway&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?style=for-the-badge&logo=docker&logoColor=white)
![Cloudinary](https://img.shields.io/badge/Cloudinary-images-3448C5?style=for-the-badge&logo=cloudinary&logoColor=white)

</div>

---

## ✨ What it does

| | |
|---|---|
| 🔐 **JWT authentication** | Sign-up, login and global roles (`USER` / `ADMIN`) |
| 🏰 **Campaigns** | Owner and players, invite code, cover image, active or archived campaigns |
| 🧙 **Characters** | PCs and NPCs linked to one or more campaigns |
| 📈 **Experience** | XP log per session and per participant |
| 📖 **Compendium** | Spells (by class and level), feats with prerequisites, and rules |
| 🛠️ **Homebrew** | Each user creates their own spells, feats and rules, and enables them in their campaigns |

The frontend lives in the **`globinMasterFront`** repository (Next.js) and consumes this API.

> The app is in Spanish, so validation and error messages returned by the API are in Spanish too.

## 🏗️ Architecture

```mermaid
flowchart LR
    U([👤 User]) --> F[Next.js<br/>globinMasterFront]
    F -- "REST + JWT" --> A[Spring Boot API<br/>:8080]
    A -- "JPA / Hibernate" --> D[(MySQL 8.0<br/>:3307)]
    A -- "image uploads" --> C[☁️ Cloudinary]
    M[Flyway] -. "migrates on startup" .-> D
```

- Hibernate runs with `ddl-auto=validate`: **the schema is defined by Flyway only**, never by Hibernate.
- The code is organized **by feature**: each package has its own entity, repository, service, controller and DTOs.

## 🚀 Getting started

> **Requirements:** JDK 21 and Docker with Docker Compose. You don't need to install Maven: the repository ships the wrapper (`./mvnw`, or `mvnw.cmd` on Windows). Cloudinary is only needed for image uploads; the app starts without it.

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
| `CLOUDINARY_CLOUD_NAME` | 🖼️ | Cloudinary credentials | — |
| `CLOUDINARY_API_KEY` | 🖼️ | Cloudinary credentials | — |
| `CLOUDINARY_API_SECRET` | 🖼️ | Cloudinary credentials | — |
| `CORS_ALLOWED_ORIGINS` | | Frontend origins, comma-separated | `http://localhost:3000` |
| `SERVER_PORT` | | HTTP port | `8080` |
| `JPA_SHOW_SQL` | | Log the generated SQL | `false` |

✅ required · 🖼️ only for image uploads

No secret has a default value in `application.properties`. If a required one is missing, the app does not start.

</details>

<details>
<summary><b>👑 Creating the first admin</b></summary>

<br>

No endpoint grants the `ADMIN` role, on purpose: sign-up always creates `USER` accounts. For the first admin:

1. Register the user with `POST /auth/register`.
2. Promote it in the database, for example from MySQL Workbench connected to `127.0.0.1:3307`:

   ```sql
   UPDATE users SET role = 'ADMIN' WHERE email = 'admin@example.com';
   ```

3. Log in again: the previous token still carries the `USER` role.

</details>

## 🧪 Build and tests

```bash
./mvnw clean package                                          # compiles, tests and builds the .jar
java -jar target/GoblinMaster-0.0.1-SNAPSHOT.jar

./mvnw test -Dtest='CampaignAccessServiceTest,CharacterServiceTest'   # unit tests, no database needed
./mvnw -DskipTests package                                    # build without tests
```

`GoblinMasterApplicationTests` boots the full context, so it needs MySQL running and a complete `.env`.

## 📁 Project structure

```
src/main/java/ar/utn/tup/goblinmaster
├── auth/           sign-up, login, /auth/me and the JWT filter
├── users/          own profile, avatar and user administration
├── campaigns/      campaigns, members, invites, image and enabled homebrew
│   ├── CampaignAccessService   shared member and owner checks
│   └── xplog/      per-session experience logs
├── characters/     characters (PCs and NPCs) and their campaign links
├── magic/          spells, caster classes, schools and subschools
├── feats/          feats, types and prerequisites (groups and conditions)
├── rules/          official and homebrew rules
├── config/         security and CORS
└── common/         errors (GlobalExceptionHandler, ApiError) and Cloudinary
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
    campaigns }o--o{ spells : "campaign_spells"
    campaigns }o--o{ feats : "campaign_feats"
    campaigns }o--o{ rules : "campaign_rules"
```

- **users** has a global role, `USER` or `ADMIN`, and a unique shareable `user_code`.
- **campaign_members** assigns the `OWNER` or `PLAYER` role. Each campaign has **exactly one `OWNER`**, enforced by a unique index.
- **Feat prerequisites:** all conditions within a group are required; meeting any one group is enough.
- **Official or homebrew:** a spell, feat or rule is *official* when it has no owner (`owner_user_id` is null) and *homebrew* when it does. Campaigns enable homebrew through the `campaign_spells`, `campaign_feats` and `campaign_rules` tables.

## 🔐 Security and roles

```mermaid
sequenceDiagram
    participant C as Client
    participant A as API
    participant DB as MySQL
    C->>A: POST /auth/login
    A->>DB: check credentials
    A-->>C: { token, user }
    C->>A: GET /api/... (Authorization: Bearer token)
    A->>DB: read user role and status
    A-->>C: 200 · 401 no valid token · 403 not allowed
```

- **The role is read from the database on every request**, not from the token. A deactivated user loses access even if their token is still valid.
- Login always answers "Invalid credentials", so it never reveals whether an email exists.

| Role | Scope | Can |
|---|---|---|
| `ADMIN` | global | Create official content and manage users |
| `USER` | global | Everything else |
| `OWNER` | campaign | Edit the campaign, manage players, log XP and enable homebrew |
| `PLAYER` | campaign | View the campaign and manage their own characters |

Homebrew content is visible only to its author and to members of a campaign where it is enabled. Anyone else gets a `404`.

<details>
<summary><b>⚠️ Error format</b></summary>

<br>

Every error response uses the same body:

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
| `POST` | `/auth/register` | 🌐 |
| `POST` | `/auth/login` | 🌐 |
| `GET` | `/auth/me` | 🔑 |
| `GET` `PATCH` | `/api/users/me` | 🔑 |
| `POST` | `/api/users/me/avatar` (multipart `file`) | 🔑 |
| `GET` | `/api/users`, `/api/users/all` | 👑 |
| `POST` | `/api/users` | 👑 |
| `DELETE` | `/api/users/{id}` | 👑 |
| `POST` | `/api/users/{id}/restore` | 👑 |

</details>

<details>
<summary><b>Campaigns</b></summary>

<br>

| Method | Path | Access |
|---|---|---|
| `POST` | `/api/campaigns` | 🔑 the creator becomes OWNER |
| `GET` | `/api/campaigns` (filters `status`: `all`, `active` or `archived`; `name`) and `/api/campaigns/my` | 🔑 only campaigns the user belongs to |
| `GET` | `/api/campaigns/{id}` | 👥 |
| `PATCH` `DELETE` | `/api/campaigns/{id}` | 🏰 |
| `POST` | `/api/campaigns/join` (`{ "code": "…" }`) | 🔑 |
| `GET` | `/api/campaigns/{id}/members` | 👥 |
| `POST` | `/api/campaigns/{id}/members` | 🏰 |
| `DELETE` | `/api/campaigns/{id}/members/{userId}` | 🏰 |
| `POST` | `/api/campaigns/{id}/transfer-owner` | 🏰 |
| `GET` | `/api/campaigns/{id}/characters` | 👥 |
| `DELETE` | `/api/campaigns/{id}/characters/{characterId}` | 🏰 |
| `POST` | `/api/campaigns/{id}/image` (multipart `file`) | 🏰 |
| `GET` | `/api/campaigns/{id}/homebrew` | 👥 |
| `POST` `DELETE` | `/api/campaigns/{id}/homebrew/{spells\|feats\|rules}/{itemId}` | 🏰 |
| `GET` | `/api/campaigns/{id}/xp-logs` | 👥 paginated |
| `GET` | `/api/campaigns/{id}/xp-logs/by-participant/{userId}` | 👥 |
| `POST` | `/api/campaigns/{id}/xp-logs` | 🏰 the author comes from the token |

</details>

<details>
<summary><b>Characters</b></summary>

<br>

| Method | Path | Access |
|---|---|---|
| `POST` | `/api/characters` | 🔑 the owner comes from the token |
| `GET` | `/api/characters` | 🔑 own characters only |
| `GET` `PATCH` `DELETE` | `/api/characters/{id}` | owner, or OWNER of a campaign that contains it |
| `POST` | `/api/characters/{id}/campaigns/{campaignId}` | campaign member who owns the character, or OWNER |

</details>

<details>
<summary><b>Spells</b></summary>

<br>

| Method | Path | Access |
|---|---|---|
| `GET` | `/api/magic/spells?q=&official=` | 🌐 signed out, or with `official=true`, returns official spells only; signed in, it adds the user's own |
| `GET` | `/api/magic/spells/{id}` | 🌐 (homebrew follows the visibility rules) |
| `GET` | `/api/magic/spells/by-class/{classId}` | 🌐 includes the per-class level in `classLevels` |
| `GET` | `/api/magic/spells/by-class/{classId}/level/{level}` | 🌐 |
| `GET` | `/api/magic/spells/mine` | 🔑 |
| `POST` | `/api/magic/spells` | 🔑 spells created by an ADMIN are official |
| `PUT` `DELETE` | `/api/magic/spells/{id}` | owner or 👑 |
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
