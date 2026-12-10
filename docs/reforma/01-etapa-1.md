# Reforma: Etapa 1, nueva organización de la aplicación

Fecha: 2026-12-08. La etapa parte de la auditoría de [`00-auditoria-inicial.md`](00-auditoria-inicial.md). La aplicación deja de ser un compendio de Pathfinder y pasa a girar alrededor de las campañas.

## Decisiones del usuario

- **Biblioteca:** pasa a `/biblioteca/...`. Las rutas viejas redirigen con un 308.
- **Gestor de tiradas:** por ahora es una página "Próximamente". El gestor real llega en la Etapa 4.
- **D&D y Otros sistemas:** se muestran, marcados como "Próximamente".
- **Últimas campañas usadas:** se guardan en el backend, con la migración V53.

## Cambios

### Navegación

- **Orden de la barra:** Inicio · Mis campañas (con sesión) · Herramientas ▾ · Biblioteca ▾, más el idioma y el menú de la cuenta (Perfil, Admin y Cerrar sesión).
- **Herramientas:** Gestor de iniciativa y Gestor de tiradas (con la marca "Pronto").
- **Biblioteca:**
  - Pathfinder: Reglas, Dotes y Conjuros.
  - D&D y Otros sistemas.
  - Contenido casero (solo con sesión).
- **Desplegables (`NavDropdown`):**
  - Usan el patrón *disclosure*: un botón con `aria-expanded` y una lista de links.
  - Se cierran con Escape, que devuelve el foco al botón, con un clic afuera, al sacar el foco y al cambiar de ruta.
  - El grupo se marca como activo si la página actual es de alguno de sus links.
- **Menú móvil:** tiene las mismas secciones, con encabezados.
- **Pie de página:** reorganizado con el mismo orden.
- **Rutas:** todas salen de `src/lib/routes.ts` (`ROUTES`, `PRIVATE_PREFIXES` y `LEGACY_ROUTES`). Un sistema de rol nuevo se suma ahí y en la sección Biblioteca de `NavBar.tsx`.

### Dashboard (`/`)

- **Qué se muestra:** con la cookie de sesión, el servidor muestra el dashboard; sin ella, la portada. Si la sesión venció, el dashboard cae en la portada.
- **Orden del dashboard:**
  1. Saludo y botones "Unirme con código" y "Nueva campaña".
  2. **Seguí donde quedaste:** las últimas 4 campañas abiertas.
  3. **Campañas activas:** hasta 6, con "Ver todas".
  4. **Herramientas de la mesa.**
  5. Una línea discreta con la biblioteca.
- **Portada:** el texto ya no depende del sistema de juego ("Tu mesa de rol, en orden.") y los accesos van de campañas a biblioteca.
- **Login y registro:** sin `next`, ahora llevan a `/`. Antes llevaban a `/campanas`.

### Mis campañas

- **Título:** "Mis campañas".
- **Pestañas Activas / Archivadas / Todas:**
  - Muestran su total.
  - Se traen todas una sola vez y se filtran en el navegador. La búsqueda por nombre sigue en el servidor.
  - En "Todas", las archivadas van al final y atenuadas.
- **`CampaignCard`:** es un componente compartido (`src/components/campaigns/CampaignCard.tsx`). Toda la tarjeta abre la campaña, y "Participantes" lleva directo a esa pestaña.
- **Detalle de campaña:**
  - La pestaña activa va en `?tab=`.
  - Al cargar, la página registra la apertura de la campaña.
- **Funciones existentes:** no se quitó ninguna. Siguen igual crear, unirse, editar, archivar o reactivar, el código de invitación, dejar la campaña, transferirla, los miembros, los personajes, la XP, el contenido casero y "Preparar combate", que ahora abre `/herramientas/iniciativa`.

### Rutas

| Nueva | Antes |
|---|---|
| `/herramientas`, `/herramientas/tiradas` | No existían |
| `/herramientas/iniciativa` | `/iniciativa` |
| `/biblioteca`, `/biblioteca/pathfinder`, `/biblioteca/dnd`, `/biblioteca/otros-sistemas` | No existían |
| `/biblioteca/pathfinder/{conjuros,dotes,reglas}[/…]` | `/{conjuros,dotes,reglas}[/…]` |
| `/biblioteca/contenido-casero` (privada) | `/reglas-caseras` |

Las rutas en inglés del front original también se redirigieron directo al destino final, sin encadenar redirecciones.

### Backend y base de datos

- **V53** (`V53__campaign_members_last_opened.sql`): agrega `campaign_members.last_opened_at DATETIME(6) NULL` y el índice `(user_id, last_opened_at)`. Solo agrega una columna, así que no se pierden datos.
- **`POST /api/campaigns/{id}/opened`:**
  - Puede usarlo cualquier miembro, también si la campaña está archivada. Responde 204.
  - Hace un UPDATE directo, así que no toca `campaigns.updated_at`.
- **`GET /api/campaigns/recent?limit=`:**
  - `limit` va de 1 a 20 (4 por defecto). Fuera de ese rango responde 400.
  - Ordena por apertura, de la más reciente a la más vieja.
  - `CampaignResponse` suma `lastOpenedAt`, que es nullable.
- **Permisos:** no hizo falta otro ajuste. La navegación nueva no expone nada que antes fuera privado: las herramientas y la biblioteca de Pathfinder siguen siendo públicas, y el contenido casero sigue siendo privado (middleware + `ProtectedRoute`).
- **Mensaje nuevo:** `error.campaign.invalidLimit`, en español e inglés.

## Archivos

**Backend**
- `db/migration/V53__campaign_members_last_opened.sql` (nuevo)
- `campaigns/CampaignMember.java`
- `campaigns/CampaignMemberRepository.java`
- `campaigns/CampaignRepository.java`
- `campaigns/CampaignService.java`
- `campaigns/CampaignController.java`
- `campaigns/dto/CampaignResponse.java`
- `messages.properties` y `messages_en.properties`
- Tests: `campaigns/CampaignRecentIT.java` (nuevo) y `campaigns/QueryCountIT.java`

**Frontend, archivos nuevos**
- `src/lib/routes.ts` + `routes.test.ts`
- `src/components/layout/NavDropdown.tsx` + `NavBar.test.tsx`
- `src/components/dashboard/Dashboard.tsx` + `Dashboard.test.tsx`
- `src/components/home/Landing.tsx` (la portada que antes estaba en `app/page.tsx`)
- `src/components/campaigns/CampaignCard.tsx`
- `src/components/ui/Tiles.tsx` (`TileGrid` y `ComingSoon`)
- Páginas: `app/herramientas/{page,tiradas/page}.tsx` y `app/biblioteca/{page,pathfinder/page,dnd/page,otros-sistemas/page}.tsx`
- E2E: `e2e/navegacion.spec.ts`

**Frontend, archivos movidos (sin reescribirlos)**
- `app/{conjuros,dotes,reglas}` → `app/biblioteca/pathfinder/…`
- `app/reglas-caseras` → `app/biblioteca/contenido-casero`
- `app/iniciativa` → `app/herramientas/iniciativa`

**Frontend, archivos modificados**
- Layout y páginas:
  - `app/page.tsx`
  - `app/campanas/page.tsx` y `app/campanas/[id]/page.tsx`
  - `app/login/page.tsx` y `app/register/page.tsx`
  - `components/layout/NavBar.tsx` y `components/layout/Footer.tsx`
- Rutas y API:
  - `middleware.ts` y `middleware.test.ts`
  - `next.config.ts`
  - `api/campaignsApi.ts` y `api/featsApi.ts`
  - `ui/index.ts`
- Links reemplazados por `ROUTES`:
  - las páginas de la biblioteca y sus `*View.tsx`
  - `admin/page.tsx` y `perfil/page.tsx`
  - `CharactersPanel.tsx`, `HomebrewPanel.tsx` y `SpellList.tsx`
- Textos: `messages/es.json` y `messages/en.json` (`nav`, `home`, `campaigns`, `footer`, `meta`, y los namespaces nuevos `dashboard`, `toolsPage`, `libraryPage` y `comingSoon`).
- E2E:
  - `smoke`, `seguridad`, `legal` y `mobile-a11y`
  - `teclado`, `contenido` y `auth`
  - `playwright.config.ts`: ahora acepta `E2E_API_PORT`.

**Documentación**
- Los READMEs en español e inglés de los dos proyectos.
- `docs/testing.md` de los dos proyectos.
- Este informe y el de la auditoría.
- `CLAUDE.md`.

## Pruebas (ejecutadas el 2026-12-08)

| Comando | Resultado |
|---|---|
| `./mvnw verify` | ✅ 37 unitarios + 84 de integración, 0 fallos. Incluye RC-01..06 y PF-02 de recientes. Cobertura combinada: 80,7 % de líneas y 64,2 % de ramas |
| Backend contra la base de desarrollo (con datos) | ✅ V53 aplicada en 0,12 s y esquema validado. Smoke con curl: `/opened` 204, `/recent` con `lastOpenedAt`, `limit=0` 400, anónimo 401 |
| `npm run lint` / `typecheck` / `build` | ✅ Sin errores |
| `npm test` | ✅ 90 tests en 17 archivos |
| `npm run test:e2e` | ✅ 34 pasan y 1 se omite (E-09 solo corre en mobile). La primera corrida encontró dos fallos reales en los totales de las pestañas (contraste y nombre accesible), que se corrigieron |
| Revisión manual con Playwright | ✅ Dashboard con y sin recientes, desplegable Biblioteca, "Mis campañas" con totales y menú móvil |

## Notas

- **Puerto 8081:** en esta máquina lo ocupaba otro programa (un servidor de Expo). Por eso `playwright.config.ts` acepta `E2E_API_PORT`, y los E2E se corrieron con `E2E_API_PORT=8082`.
- **Datos de prueba en la base de desarrollo:** en el smoke se creó la campaña "Prueba Etapa 1" para el usuario `testgoblin@example.com`. Se puede archivar o borrar sin problema.
- **"Seguí donde quedaste":** la apertura se registra cuando la página de la campaña termina de cargar. Si alguien sale antes, esa visita no cuenta.
