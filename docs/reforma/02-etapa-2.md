# Reforma: Etapa 2, ventanas flotantes e independientes

Fecha: 2026-12-08. Parte de la Etapa 1 ([`01-etapa-1.md`](01-etapa-1.md)). Las herramientas de mesa (gestor de iniciativa y, cuando llegue en la Etapa 4, gestor de tiradas) ya no viven solo en su página: se abren en ventanas flotantes dentro de la app o en ventanas independientes del navegador, y el combate de una campaña se guarda en el backend.

## Decisiones del usuario

- **Combate sin campaña** (el de "Herramientas"):
  - Es local: solo sobrevive a una recarga accidental de la página.
  - Se puede vaciar y volver a llenar.
  - No va al backend.
- **Combate de campaña:**
  - El backend guarda **solo el último** de cada campaña.
  - Sirve para seguirlo en otra sesión o desde otro dispositivo, con la opción de empezar de cero.
- **Disposición de las ventanas flotantes** (cuáles están abiertas, su posición y su tamaño):
  - Se guarda en el navegador (`localStorage`), por dispositivo.
  - No va al perfil: una posición pensada para un monitor grande no sirve en una notebook.

Extra pedido al cierre de la Etapa 1: el favicon pasa a ser el d20 de la marca (`src/app/icon.svg`, con variante para modo oscuro). Se quitó el `favicon.ico` genérico de Next.

## Auditoría previa (lo que condicionó el diseño)

| Tema | Estado encontrado | Consecuencia |
|---|---|---|
| Sesión | JWT en la cookie `HttpOnly` `gm_session`, del mismo origen gracias al proxy de Next. CSRF con doble envío (`XSRF-TOKEN`) | Una ventana nueva **comparte la sesión** sin pasar nada por la URL. Verificado en E2E |
| Sincronización entre pestañas | No había ninguna. Además, después de un logout en otra pestaña, un 401 no cerraba la sesión local: `http.ts` solo avisaba si existía `gm_auth`, y el backend ya la había borrado | Se agregó un canal de sesión y el 401 avisa siempre (lo filtra `AuthHydration`) |
| Estado del gestor | `useIniciativaStore` solo en memoria | Una ventana nueva lo abría vacío: hacía falta persistir y sincronizar |
| Cabeceras | COOP `same-origin` (conserva `window.opener` entre páginas del mismo origen); la CSP no restringe `window.open` ni `BroadcastChannel`; `X-Frame-Options: DENY` | No hubo que tocar la CSP. Las ventanas son ventanas del navegador, no iframes |
| `Modal` | Vuelve `inert` a todo hijo de `<body>` sin `data-modal-keep` | Correcto: con un modal abierto, las ventanas flotantes también quedan inertes |
| `GestorIniciativa` | Atado al layout de página (`sticky top-16`, `-mx-4`, breakpoints del viewport) | Pasó a usar **container queries** y una variante `embedded` |
| Layout | Un solo `layout.tsx` con barra y pie | `AppShell` elige el marco según la ruta |

## Arquitectura

```mermaid
flowchart LR
  subgraph Pestaña principal
    P[Página /herramientas/iniciativa]
    F[Ventana flotante]
    W[(useWorkspaceStore<br/>localStorage)]
  end
  subgraph Ventana independiente
    V[/ventana/iniciativa]
  end
  L[(Combate local<br/>sessionStorage)]
  C[CampaignCombat<br/>uno por campaña y ventana]
  BC{{BroadcastChannel<br/>gm:iniciativa · gm:sesion}}
  API[(Backend<br/>/api/campaigns/{id}/encounter)]
  P --- L
  F --- L
  F --- C
  V --- C
  L <--> BC
  C <--> BC
  V <--> BC
  C <-->|GET / PUT con versión / DELETE| API
  F -.posición y tamaño.-> W
```

### 1. Ventanas flotantes (dentro de la app)

- **`useWorkspaceStore`** (`src/store/useWorkspaceStore.ts`): lista de ventanas con `{ id, tool, campaignId, campaignName, x, y, w, h, minimized, z }`.
  - Hay una ventana por herramienta y contexto (`initiative:local`, `initiative:12`). Abrir una que ya existe la restaura y la pasa adelante.
  - El orden de apilado es un contador `topZ`.
  - `clampRect` mantiene cada ventana dentro de la pantalla y debajo de la barra, con un tamaño mínimo de 320×240.
  - Se persiste en `localStorage` (`gm:ventanas`) con `skipHydration`. `WorkspaceLayer` la restaura al montarse, así el HTML del servidor coincide con el primer render.
- **`FloatingWindow`** (`src/components/workspace/FloatingWindow.tsx`): un `section role="dialog" aria-modal="false"` con título.
  - **Mouse:** se arrastra por la barra de título y se redimensiona desde la esquina, con Pointer Events y captura de puntero. No usa dependencias nuevas.
  - **Teclado:** el botón de mover acepta las flechas, y Mayús + flechas cambia el tamaño.
  - **Botones:** "otra ventana", minimizar y cerrar.
  - **Orden:** tocarla o enfocarla la pasa adelante.
  - **Minimizada:** queda montada y oculta, así no pierde su estado.
  - **Celular:** ocupa toda la pantalla debajo de la barra.
- **`WorkspaceLayer`**: va en el `AppShell`, así las ventanas siguen abiertas al navegar.
  - Tiene la barra de ventanas minimizadas.
  - Las ventanas de campañas solo se muestran con sesión.
  - **Capa `z-[25]`:** encima del contenido (la barra de turno es `z-20`) y debajo del header (`z-30`, con sus menús), de los modales (`z-50`) y de los avisos (`z-60`).
- **Registro de herramientas** (`src/components/workspace/tools.tsx`): ícono, título y `render({ campaignId, embedded })` de cada una.
  - Para sumar una herramienta: su `ToolId` en `routes.ts`, sus páginas y una entrada en el registro. El núcleo no cambia.
  - El gestor de tiradas muestra por ahora el aviso "Próximamente".

### 2. Ventanas independientes (del navegador)

- **Rutas:** `/ventana/iniciativa` y `/ventana/tiradas`, generadas con `ROUTES.window(tool, campaignId)`.
  - `AppShell` las muestra sin barra, sin pie y sin ventanas flotantes.
  - Llevan `robots: noindex`.
- **Apertura** con `openToolWindow` (`src/components/workspace/openToolWindow.ts`):
  - Llama a `window.open` **dentro del manejador del clic**; si no, el navegador la bloquea.
  - Usa un nombre fijo (`gm-initiative-12`), así al reabrirla se reutiliza la misma ventana.
  - Le da tamaño y posición propios.
  - Si el navegador la bloquea igual, `ToolLaunchButtons` muestra un aviso con un link para abrirla en una pestaña.
- **Lanzadores:** `ToolLaunchButtons` ofrece tres opciones: "En la página", "Ventana flotante" y "Otra ventana". Están en:
  - `/herramientas` y el dashboard (`ToolCards`);
  - la página de cada herramienta;
  - el detalle de la campaña ("Herramientas de la campaña", solo para el director);
  - cada ventana flotante (botón "otra ventana").
- **Si se cierra la ventana principal**, la independiente sigue funcionando:
  - tiene su propia sesión (la cookie);
  - su estado vive en su `sessionStorage` (copiado al abrirla) o en el backend;
  - no depende de `window.opener`.

### 3. Sincronización (sin duplicar datos)

- Se evaluaron tres mecanismos:
  - **Eventos `storage`:** solo sirven con `localStorage`, que el usuario descartó para el combate local.
  - **Consultas periódicas al backend:** no aplican al combate local y agregan tráfico.
  - **`BroadcastChannel`:** fue el elegido.
- **`BroadcastChannel`, como mecanismo:**
  - Es del mismo origen y no pasa por la red.
  - Está soportado por todos los navegadores actuales.
  - Si no existe, cada ventana funciona igual, solo que sin sincronizarse.
- **Canal `gm:iniciativa`** (`src/lib/iniciativa/channel.ts`), con cuatro tipos de mensaje:
  - `state`: alguien cambió el combate;
  - `hello`: una ventana nueva pide el estado actual;
  - `version`: se guardó en el backend con esta versión;
  - `reset`: se empezó de cero.
- **Clave de cada combate:** `local` o `c:<id>`. Cada ventana ignora sus propios mensajes (`WINDOW_ID`) y aplica los ajenos sin volver a publicarlos.
- **Combate sin campaña** (`src/lib/iniciativa/localCombat.ts`):
  - Es el `useIniciativaStore` de siempre, ahora con `persist` en **`sessionStorage`**.
  - Sobrevive a una recarga, y la ventana abierta desde la pestaña arranca con una copia.
  - Al conectarse saluda; si otra ventana ya lo tiene abierto, adopta su estado.
  - Se borra al cerrar sesión.
- **Combate de campaña** (`src/lib/iniciativa/campaignCombat.ts`, clase `CampaignCombat`, una por campaña y ventana):
  - **Fuente de verdad:** el backend. Lo carga de ahí.
  - **Guardado:**
    - Cada cambio se guarda después de 600 ms sin cambios nuevos, así varios clics seguidos son un solo guardado.
    - Se manda la `version` que se cargó.
    - Si responde **409** (otro dispositivo o ventana lo cambió, o la campaña se archivó), avisa, recarga el del backend y lo reparte a las demás ventanas.
  - **"Empezar de cero":** `DELETE` y mensaje `reset`.
  - **Campaña archivada:** solo lectura, sin guardar nada.
  - **Estado visible:** "Guardando…", "Guardado" o el error con "Reintentar".
- **El gestor no sabe de dónde viene el combate:** `IniciativaProvider` + `useIniciativa(selector)` eligen el store (el local por defecto). La página y las ventanas flotantes de una misma pestaña comparten la misma instancia.

### 4. Sesión, permisos y seguridad

- **Sesión compartida:** la cookie es del mismo origen, así que la ventana nueva la manda sola. **En la URL solo va `?campana=<id>`, nunca el token.** RT-05 lo controla.
- **`?campana=` es solo contexto y no da permisos:**
  - **En el servidor:** el middleware exige la cookie de sesión en `/herramientas/*` y `/ventana/*` cuando tienen `?campana=` (RT-06). Sin ella, redirige al login con `next`.
  - **En el cliente:** la ventana carga la campaña y verifica que el usuario sea el director. Si es un jugador, muestra "Solo el director de la campaña…".
  - **En el backend:** `ensureOwner` para leer y `ensureOwnerOfActive` para escribir. Jugadores y ajenos reciben 403, y la respuesta no filtra datos (EN-02, RF2-04).
- **Por qué solo el director:** el combate puede tener PG y PNJ que los jugadores no deberían ver. Una vista para jugadores, si hace falta, se puede sumar en la Etapa 4 o la 5.
- **Login y logout entre ventanas** (`src/lib/sessionChannel.ts`, canal `gm:sesion`, sin datos de la sesión):
  - **Logout en una ventana**, en todas las demás:
    - se cierra la sesión local sin volver a llamar al backend;
    - se borran el combate local y los de campañas en memoria;
    - se cierran las ventanas flotantes de campañas.
  - Si la página necesita sesión (una ruta privada o una herramienta con `?campana=`), vuelve al login.
  - **Login en una ventana:** las demás vuelven a preguntar `/auth/me`.
  - **401:** avisa aunque `gm_auth` ya no exista, y `AuthHydration` solo actúa si la ventana tenía sesión.
- **Cabeceras:** no hubo que tocar la CSP ni COOP. Las ventanas son del mismo origen; no se usan iframes (siguen prohibidos) ni workers.

## Backend y base de datos

- **V54** (`V54__campaign_encounters.sql`) crea dos tablas nuevas, sin tocar las existentes:
  - **`campaign_encounters`:**
    - `campaign_id` UNIQUE (un combate por campaña), `round_number`, `version`, `updated_at` y `updated_by_user_id`.
    - FK a `users` con `ON DELETE SET NULL`.
    - CHECK de la ronda y de la versión.
  - **`campaign_encounter_combatants`:**
    - Columnas: `position` (UNIQUE por combate), `character_id` nullable (FK a `characters`, `ON DELETE SET NULL`), `name`, `kind` (`PC`, `NPC_ENEMY`, `NPC_ALLY`, `NPC_NEUTRAL`), `hp`, `hp_max`, `initiative_mod`, `initiative_roll`, `current_turn` y `defeated`.
    - CHECKs de rango y `ON DELETE CASCADE` desde el combate.
- **Paquete `campaigns/encounter`:**
  - **`GET /api/campaigns/{id}/encounter`:** 200, o 204 si no hay combate.
  - **`PUT`:** reemplaza el combate con control de versión. Responde 409 si la versión no coincide o si el combate fue borrado mientras tanto.
  - **`DELETE`:** borra el combate.
  - **Validación:**
    - hasta 100 combatientes;
    - un solo combatiente con el turno;
    - un `characterId` tiene que ser un personaje activo de la campaña.
  - **Mensajes:** en `messages.properties` y `messages_en.properties`.
- **No se agregó nada para las ventanas en sí:** su disposición es del dispositivo y se guarda en `localStorage`.
- **Etapa 3:** el combate guarda una copia de los datos de cada combatiente. Así el combate sigue siendo válido aunque después cambie el personaje, y no se duplica la tabla `characters`.

## Otros cambios del front

- `GestorIniciativa`:
  - usa container queries (`@container`, `@md:`, `@xl:`, `@3xl:`) en él y en `FilaCombatiente`;
  - suma las props `embedded`, `status` y `extraActions`;
  - tiene un modo de solo lectura.
- `/herramientas`, el dashboard y la página de cada herramienta muestran las tres formas de abrirla.
- "Preparar combate" (en la campaña):
  - carga el combate en la campaña, que se guarda en el backend;
  - si ya había uno a medias, pide confirmación antes de reemplazarlo;
  - abre `/herramientas/iniciativa?campana=<id>`.
- Íconos nuevos: `external`, `minimize` y `window`.
- Textos nuevos en `messages/{es,en}.json`:
  - un namespace nuevo, `windows` (`workspace` ya lo usaba el gestor de contenido);
  - claves nuevas en `initiative`, `encounter`, `campaigns`, `errors` y `toolsPage`.

## Archivos

**Backend**
- `db/migration/V54__campaign_encounters.sql` (nuevo)
- Paquete `campaigns/encounter/` (nuevo): `CampaignEncounter`, `EncounterCombatant`, `CombatantKind`, `CampaignEncounterRepository`, `CampaignEncounterService`, `CampaignEncounterController` y `dto/`
- `messages.properties` y `messages_en.properties`
- Tests: `campaigns/encounter/EncounterIT.java` (nuevo)

**Frontend, archivos nuevos**
- **API y lógica:**
  - `src/api/encounterApi.ts`
  - `src/lib/iniciativa/{channel,localCombat,campaignCombat}.ts`
  - `src/lib/sessionChannel.ts`
  - `src/store/useWorkspaceStore.ts`
- **Componentes:**
  - `src/components/initiative/{IniciativaContext,IniciativaTool,IniciativaPage}.tsx`
  - `src/components/workspace/{FloatingWindow,WorkspaceLayer,ToolLaunchButtons,ToolCards,ToolWindowPage,tools}.tsx` y `openToolWindow.ts`
  - `src/components/layout/AppShell.tsx`
  - `src/components/campaigns/CampaignTools.tsx`
- **Páginas y favicon:**
  - `src/app/ventana/{iniciativa,tiradas}/page.tsx`
  - `src/app/icon.svg` (se borró `src/app/favicon.ico`)
- **Tests:**
  - `lib/iniciativa/{channel,campaignCombat}.test.ts`
  - `lib/sessionSync.test.ts`
  - `store/useWorkspaceStore.test.ts`
  - `components/workspace/FloatingWindow.test.tsx`
  - `e2e/ventanas.spec.ts`

**Frontend, archivos modificados**
- **Layout y páginas:**
  - `app/layout.tsx`
  - `app/herramientas/{page,iniciativa/page,tiradas/page}.tsx`
  - `app/campanas/[id]/page.tsx`
  - `components/dashboard/Dashboard.tsx`
- **Gestor y campaña:**
  - `components/initiative/{GestorIniciativa,FilaCombatiente,AgregarCombatienteModal}.tsx`
  - `components/campaigns/{CharactersPanel,EncounterModal}.tsx`
- **Sesión, rutas y stores:**
  - `store/{useIniciativaStore,useAuthStore}.ts`
  - `components/AuthHydration.tsx`
  - `lib/http.ts`
  - `lib/routes.ts`
  - `middleware.ts`
- **Otros:**
  - `components/ui/Icon.tsx`
  - `messages/{es,en}.json`
- **Tests:** `lib/routes.test.ts` y `middleware.test.ts`

**Documentación:** este informe, los READMEs en español e inglés de los dos proyectos, `docs/testing.md` de los dos proyectos y `CLAUDE.md`.

## Pruebas (ejecutadas el 2026-12-08)

| Comando | Resultado |
|---|---|
| `./mvnw verify` | ✅ 37 unitarios + 91 de integración, 0 fallos. Incluye EN-01..07 y V54 sobre una base vacía. Cobertura combinada: 81,5 % de líneas y 64,8 % de ramas |
| Backend contra la base de desarrollo (con datos) | ✅ Esquema en versión 54 y validado por Hibernate |
| `npm run lint` / `typecheck` / `build` | ✅ Sin errores |
| `npm test` | ✅ 110 tests en 22 archivos. Incluye RT-05..06, CB-01..08, WS-01..07 y SS-01..03 |
| `npm run test:e2e` (`E2E_API_PORT=8082`) | ✅ 39 pasan y 1 se omite (E-09 solo corre en mobile). Incluye RF2-01..05, con axe sin violaciones en una ventana flotante abierta y en `/ventana/iniciativa` |
| Revisión manual con Playwright (`localhost:3002`) | ✅ Lo que se probó: <br>• dos ventanas flotantes, arrastre, redimensión y minimizar; <br>• una ventana independiente sin barra, sincronizada en las dos direcciones; <br>• un combate de campaña guardado y visto desde otro navegador; <br>• "Empezar de cero" y el 409 con una versión vieja; <br>• la redirección al login de un anónimo con `?campana=` |

**Fallo real encontrado y corregido:** RF2-05 mostró que una ventana flotante, entonces en `z-[45]`, tapaba el menú de la cuenta y los desplegables de la barra. Con una ventana abierta arriba a la derecha no se podía cerrar sesión. La capa pasó a `z-[25]` y las ventanas ya no suben por encima de la barra.

## Límites conocidos

- **Combate local en otra pestaña:** si se abre la herramienta en una pestaña que no es una ventana abierta desde la app, arranca vacía o adopta el combate de las ventanas que ya lo tienen abierto (por el saludo). Al cerrarse todas las pestañas, el combate local se pierde. Es lo que se acordó: solo sobrevive a una recarga.
- **Ediciones simultáneas del combate de campaña** en dos dispositivos sin conexión entre sí: gana el primero que guarda y el otro recarga (409). No hay fusión de cambios.
- **Sincronización entre ventanas:** necesita `BroadcastChannel`, que está en todos los navegadores actuales. Sin él, cada ventana funciona por su cuenta.
- **Gestor de tiradas:** la ventana muestra "Próximamente" hasta la Etapa 4.
- **Build con `next dev` levantado:** compilar sobre la misma `.next` rompe el servidor de desarrollo. Hay que usar `NEXT_DIST_DIR`, como hacen los E2E con `.next-e2e`.
