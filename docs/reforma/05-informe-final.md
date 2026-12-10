# Reforma "Goblin Master centrado en campañas": Etapa 5 e informe final

**Fecha:** 2026-12-08. **Alcance:** integración, pruebas y estabilización de las Etapas 1 a 4, sin funcionalidades nuevas.

Este documento es el informe final de la reforma (punto 5.6). El detalle de cada etapa está en su informe:

- [`01-etapa-1.md`](01-etapa-1.md): navegación y dashboard.
- [`02-etapa-2.md`](02-etapa-2.md): ventanas flotantes e independientes.
- [`03-etapa-3.md`](03-etapa-3.md): PJ y PNJ con ficha, atributos y notas.
- [`04-etapa-4.md`](04-etapa-4.md): tiradas, secretas y grupales.

Regla de este informe: **solo figura como pasada una prueba que se corrió**. Lo que no se corrió está en "No probado".

## 1. Decisiones del usuario (Etapa 5)

1. **Director limitado:**
   - El director de una campaña **activa** donde está el PJ puede editar su ficha y su imagen.
   - Dar de baja el personaje entero queda solo para su creador y su jugador. El director lo quita de su campaña.
   - Desde una campaña archivada, el director lee pero no edita.
2. **Código de invitación:** solo el director lo recibe. El backend dejó de mandárselo a los jugadores.
3. **V57:** las FK de las tablas nuevas hacia `campaigns` pasan de `CASCADE` a `NO ACTION`, sin tocar datos.

## 2. Funcionalidades implementadas (toda la reforma)

| Etapa | Qué quedó |
|---|---|
| 1 | Navegación Inicio · Mis campañas · Herramientas ▾ · Biblioteca ▾; dashboard con recientes, activas y herramientas; biblioteca bajo `/biblioteca` (Pathfinder, contenido casero, D&D y otros sistemas como "Próximamente"); rutas viejas con 308; todas las rutas en `src/lib/routes.ts` |
| 2 | Ventanas flotantes (mover, redimensionar, minimizar, apilar; disposición en `localStorage`) e independientes (`/ventana/...`); combate local (`sessionStorage`) y de campaña (backend, con versión); sincronización por `BroadcastChannel` (`gm:iniciativa`, `gm:sesion`) |
| 3 | Ficha de personaje (raza, clase, nivel, imagen…), PNJ ocultos hasta que el director los muestra, atributos con tipo y "solo para el director", notas con cinco visibilidades |
| 4 | Gestor de tiradas con motor propio en el backend (sin `eval`), modificadores con nombre, `kh`/`kl`; tiradas públicas, secretas (solo el director) y grupales con atributo de la ficha; historial general y de campaña |
| 5 | Correcciones de permisos y errores, combate sin pisarse, V57, limpieza de sesión entre usuarios, idioma entre ventanas y la batería de pruebas de integración, permisos y migración |

## 3. Cambios de la Etapa 5

### 3.1 Backend

- **Personajes (`CharacterService`, `CampaignCharacterRepository.existsInActiveCampaignOwnedBy`):**
  - Leer: el creador, el jugador asignado o el director de una campaña (aunque esté archivada) donde está el personaje.
  - Editar y cambiar la imagen: el creador, el jugador o el director de una campaña **activa** donde está.
  - `DELETE /api/characters/{id}`: solo el creador o el jugador. El director recibe 403 con `error.character.deleteForbidden`, que le indica que lo quite de su campaña.
  - Antes, el director de *cualquier* campaña donde estaba el PJ podía editarlo o darlo de baja para todas sus campañas, incluso desde una archivada.
- **Campañas (`CampaignService`):**
  - `joinCode` va solo cuando quien pide es el director, en todas las respuestas: crear, `/{id}`, `/`, `/my`, `/recent`, editar, código nuevo y `join`.
  - `transfer-owner` exige una campaña activa (409 si está archivada), como el resto de las escrituras.
- **Errores (`GlobalExceptionHandler`)**, que antes salían como 500:
  - `Content-Type` no soportado: 415 con mensaje (`error.mediaType`).
  - `Accept` imposible: 406 sin cuerpo.
  - Subida mal formada (`MultipartException`): 400 (`error.invalidUpload`).
  - `?sort=` por una propiedad inexistente: 400.
  - CHECK de MySQL violado (3819): 400 genérico. Cualquier otro error de datos sigue siendo un 500 genérico.
- **Combate (`CampaignEncounterRepository.findForUpdate`):** el `PUT` lee el combate con `SELECT … FOR UPDATE`. Dos guardados simultáneos con la misma versión se ordenan: uno da 200 y el otro 409, sin mezclar combatientes.
- **V57 (`V57__campaign_fk_no_action.sql`):**
  - Pasa `fk_ca_campaign`, `fk_cn_campaign` y `fk_dr_campaign` a `NO ACTION`.
  - Va en dos `ALTER` por tabla porque MySQL no deja borrar y recrear una FK con el mismo nombre en una sola sentencia (error 1826).
  - No modifica filas.

### 3.2 Frontend

- **Cambio de usuario en el mismo navegador** (`useAuthStore.claimDevice`):
  - Se guarda el id del último usuario con sesión (`gm:sesion:usuario`).
  - Si la sesión anterior terminó sin cerrarse (venció, o se borraron las cookies) y entra otra persona o nadie, se cierran las ventanas de campaña y se borran el combate y las tiradas locales del anterior.
  - Antes, la disposición guardada le mostraba a otra persona las ventanas y el nombre de campañas ajenas.
- **Dejar la campaña:** cierra sus ventanas flotantes (`closeCampaignWindows(campaignId)`).
- **Idioma:** el cambio se avisa por `gm:sesion` (`{type: "locale"}`) y las ventanas independientes recargan su contenido.
- **`ProtectedRoute`:** conserva la query (`?campana=`, pestañas) en el `next` del login.
- **Pendientes de la Etapa 4:** se quitó el "Pronto" de Tiradas en la barra y el campo `soon` sin uso de la portada.
- **Limpieza:**
  - se borraron 8 claves de mensajes sin uso, en los dos idiomas;
  - los `aria-label` del renderizador legal pasaron a mensajes;
  - el front ya trataba `joinCode` como opcional.

### 3.3 Archivos modificados en la Etapa 5

**Backend (`GoblinMaster/`)**

- `src/main/java/.../characters/CharacterService.java`
- `src/main/java/.../campaigns/CampaignCharacterRepository.java`
- `src/main/java/.../campaigns/CampaignService.java`
- `src/main/java/.../campaigns/encounter/CampaignEncounterRepository.java` y `CampaignEncounterService.java`
- `src/main/java/.../common/web/GlobalExceptionHandler.java`
- `src/main/resources/messages.properties` y `messages_en.properties`
- `src/main/resources/db/migration/V57__campaign_fk_no_action.sql` (nuevo)
- Tests nuevos:
  - `security/PermissionMatrixIT`
  - `common/web/ErrorHandlingIT`
  - `common/web/GlobalExceptionHandlerTest`
  - `config/MigrationUpgradeIT`
- Test ampliado: `campaigns/encounter/EncounterIT` (EN-08).
- Documentación:
  - `docs/seguridad.md` (2.1.1);
  - `docs/testing.md`;
  - `README.md` y `README.en.md`;
  - este informe.

**Frontend (`globinMasterFront/`)**

- `src/store/useAuthStore.ts` y `useWorkspaceStore.ts`
- `src/lib/sessionChannel.ts`
- `src/components/AuthHydration.tsx`, `ProtectedRoute.tsx`, `layout/LanguageSwitcher.tsx`, `layout/NavBar.tsx` y `home/Landing.tsx`
- `src/app/campanas/[id]/page.tsx`
- `src/app/legal/[doc]/page.tsx` y `src/lib/legalMarkdown.tsx`
- `messages/es.json` y `messages/en.json`
- Tests:
  - `src/lib/sessionChannel.test.ts` (nuevo);
  - ampliados: `store/useAuthStore.test.ts`, `store/useWorkspaceStore.test.ts`, `components/ProtectedRoute.test.tsx` y `components/layout/NavBar.test.tsx`;
  - `e2e/integracion.spec.ts` (nuevo).
- Documentación: `docs/testing.md`, `README.md` y `README.en.md`.

Los archivos de las Etapas 1 a 4 están listados en la sección "Archivos" de cada informe.

## 4. Entidades y tablas nuevas (toda la reforma)

| Tabla | Etapa | Entidad | Para qué |
|---|:-:|---|---|
| `campaign_members.last_opened_at` (columna) | 1 | `CampaignMember` | Campañas recientes del dashboard |
| `campaign_encounters` | 2 | `CampaignEncounter` | Último combate de la campaña, con versión |
| `campaign_encounter_combatants` | 2 | `CampaignEncounterCombatant` | Combatientes (copia de los datos de cada uno) |
| `characters` (columnas de la ficha) | 3 | `Character` | Raza, clase, nivel, alineamiento, imagen, descripción… |
| `campaign_characters.visible_to_players` (columna) | 3 | `CampaignCharacter` | PNJ ocultos |
| `character_attributes` | 3 | `CharacterAttribute` | Atributos del personaje o de una campaña, con `dm_only` |
| `character_notes` | 3 | `CharacterNote` | Notas por campaña y personaje, con visibilidad |
| `dice_rolls` | 4 | `DiceRoll` | La tirada (fórmula, visibilidad, tipo, ronda) |
| `dice_roll_results` | 4 | `DiceRollResult` | Un resultado por objetivo, con el desglose en JSON |

## 5. Migraciones

| Versión | Qué hace | Datos existentes |
|---|---|---|
| V53 | `campaign_members.last_opened_at` + índice | Solo agrega una columna nullable |
| V54 | `campaign_encounters` + `campaign_encounter_combatants` | Tablas nuevas |
| V55 | Ficha en `characters`, `visible_to_players` (por defecto `TRUE`), `character_attributes`, `character_notes` | Columnas nullable; los vínculos existentes siguen visibles |
| V56 | `dice_rolls` + `dice_roll_results` | Tablas nuevas |
| V57 | FK `fk_ca_campaign`, `fk_cn_campaign` y `fk_dr_campaign` a `NO ACTION` | No toca filas |

Ninguna migración aplicada se editó.

## 6. Endpoints nuevos o modificados (toda la reforma)

| Método | Ruta | Etapa | Notas |
|---|---|:-:|---|
| `POST` | `/api/campaigns/{id}/opened` | 1 | Cualquier miembro; 204 |
| `GET` | `/api/campaigns/recent?limit=` | 1 | 1..20 |
| `GET` `PUT` `DELETE` | `/api/campaigns/{id}/encounter` | 2 | Solo el director; `PUT` con `version` (409) y, desde la Etapa 5, con bloqueo de fila |
| `GET` | `/api/campaigns/{id}/characters` | 3 | Ampliado; a los jugadores no les llegan los PNJ ocultos |
| `GET` | `/api/campaigns/{id}/characters/{cid}` | 3 | Ficha vista desde la campaña |
| `PATCH` | `…/{cid}/visibility` | 3 | Solo el director |
| `POST` `PATCH` `DELETE` | `…/{cid}/attributes[/{aid}]` | 3 | |
| `GET` `POST` `PATCH` `DELETE` | `…/{cid}/notes[/{nid}]` | 3 | |
| `POST` | `/api/characters/{id}/image` | 3 | Multipart |
| `POST` | `/api/dice/roll` | 4 | Público, con límite por IP |
| `GET` `DELETE` | `/api/dice/rolls` | 4 | Historial general |
| `POST` | `/api/campaigns/{id}/rolls`, `/rolls/group` | 4 | |
| `GET` | `/api/campaigns/{id}/rolls[/{rollId}]` | 4 | Las secretas se filtran en la consulta |
| `PATCH` `DELETE` | `/api/characters/{id}` | **5** | Editar exige una campaña **activa** del director; dar de baja, creador o jugador |
| `GET` | `/api/characters/{id}` | **5** | El director lo lee también desde una campaña archivada |
| todas | `/api/campaigns…` (respuesta) | **5** | `joinCode` solo para el director |
| `POST` | `/api/campaigns/{id}/transfer-owner` | **5** | 409 con la campaña archivada |
| todas | (errores) | **5** | 415, 406, 400 para multipart, `sort` y CHECK |

## 7. Pruebas realizadas

### 7.1 Matriz de permisos (punto 5.4)

| Requisito | Prueba | Resultado |
|---|---|:-:|
| Un jugador no lee las notas privadas del director | PM-01 (API, JSON crudo), CS-04, RF3-02, RF5-01 (interfaz) | ✅ |
| Un jugador no lee tiradas secretas | PM-02 (lista, id, `filter=secret`, `filter=mine`), DR-03..05, RF4-02, RF5-01 | ✅ |
| Un jugador no modifica personajes ajenos | PM-03 (PJ ajeno y PNJ: leer, editar, baja, imagen, atributos, visibilidad), CS-05..08 | ✅ |
| Un ajeno no accede a datos de la campaña | PM-04 (**33 endpoints**, nada cambia), EN-02, DR-02, RF5-02 (interfaz, sin el nombre de la campaña ni del PNJ) | ✅ |
| Un director no accede a campañas que no dirige | PM-05 (director de A sobre B; PJ solo en B; campaña archivada), PM-06 (ADMIN) | ✅ |
| Las rutas independientes respetan la autenticación | RF2-03, RF2-04, RF5-02 (login con `next`) | ✅ |
| Los parámetros de URL no dan acceso | PM-07 (nota, atributo y tirada de A por la ruta de B; personaje de otra campaña; ids inventados), RF5-02 | ✅ |
| (Extra) El código de invitación no le llega al jugador | PM-08 | ✅ |
| (Extra) Un usuario nuevo en el mismo navegador no ve lo del anterior | WS-09..10 (unit), RF5-03 (E2E) | ✅ |

Sobre los administradores: **no hay acceso administrativo a campañas**. Un ADMIN es un usuario más para las campañas de las que no es miembro (403). Su rol sirve para el contenido oficial.

### 7.2 Base de datos (punto 5.3)

| Prueba | Resultado |
|---|:-:|
| Base limpia: V1–V57 con Testcontainers (MySQL 8.0), `validate` de Flyway y de Hibernate (`GoblinMasterApplicationIT` y todas las IT) | ✅ |
| Actualización con datos (`MigrationUpgradeIT`): de V52 con datos a V57. Lo previo queda idéntico columna por columna (MG-01), lo nuevo arranca con valores neutros (MG-02) y el esquema resultante es **idéntico** al de una base limpia: columnas, tipos, nulabilidad, valores por defecto, índices, FK con su regla y CHECK (MG-03) | ✅ |
| V57 sobre la base de desarrollo `goblinmaster` (con datos anteriores a la reforma): conteos de las 29 tablas iguales antes y después; FK con la regla esperada | ✅ |
| V57 sobre `gm_test` (la aplica el arranque de los E2E): ninguna tabla pierde filas | ✅ |
| MySQL 8.4.13 en un contenedor temporal: 55 migraciones (V1–V57, con el hueco de V18–V19) en 3,9 s, Hibernate valida, registro, campaña y tirada responden. Contenedor borrado al terminar | ✅ |
| Huérfanos (consultas de solo lectura en `goblinmaster` y `gm_test`): vínculos activos a personajes dados de baja, campañas sin OWNER o con dos, `owner_id` distinto del OWNER, atributos y notas sin vínculo, tiradas sin resultados, combatientes de otra campaña, miembros con la cuenta dada de baja | ✅ 0 en todos |
| Todas las columnas `*_id` internas tienen FK. Las que no la tienen son identificadores externos (`external_id`, `*_public_id`) | ✅ |
| FK: 44 (21 `NO ACTION`, 16 `CASCADE`, 6 `SET NULL`, 1 `RESTRICT`). Detalle en `docs/seguridad.md` 2.1.1 | ✅ |

### 7.3 Compatibilidad (punto 5.5)

| Requisito | Cómo se probó | Resultado |
|---|---|:-:|
| Las campañas existentes siguen funcionando | Base de desarrollo, campaña creada antes de las Etapas 2–4: abre, lista su personaje, combate (204) y tiradas (200); MG-01 | ✅ |
| Los usuarios existentes pueden ingresar | `testgoblin@example.com` (creado antes de la reforma): login 200 y `/auth/me` | ✅ |
| Las funciones anteriores siguen disponibles | Toda la suite anterior (unitarias, IT, Vitest y E2E de las fases y etapas anteriores) | ✅ |
| La biblioteca de Pathfinder conserva sus datos | 1683 conjuros, 227 dotes y 151 reglas por la API después de V57; RF5-05 abre listas y fichas | ✅ |
| La iniciativa no se rompió | E-07, RF2-01..05 y RF5-01 (combate de campaña en una ventana independiente) | ✅ |

## 8. Resultados

### 8.1 Backend

| Comando | Resultado |
|---|---|
| `./mvnw -q compile` | ✅ |
| `./mvnw verify` | ✅ **105 casos unitarios + 125 de integración, 0 fallos** (`BUILD SUCCESS`) |
| Cobertura JaCoCo | Combinada **87,7 % de líneas y 75,7 % de ramas** (Etapa 4: 85,0 % / 74,3 %). Solo unitarios: 17,5 % / 23,6 %. Solo IT: 85,1 % / 65,3 % |
| Arranque contra la base de desarrollo | ✅ V57 aplicada en 0,16 s y esquema validado |

### 8.2 Frontend

| Comando | Resultado |
|---|---|
| `npm run lint` | ✅ Sin errores |
| `npm run typecheck` | ✅ Sin errores |
| `npm test` | ✅ **128 tests en 26 archivos, 0 fallos** |
| `NEXT_DIST_DIR=.next-build npm run build` | ✅ |

### 8.3 E2E

| Comando | Resultado |
|---|---|
| `./mvnw -q package -DskipTests` + `E2E_API_PORT=8082 npx playwright test` (suite completa) | ✅ **49 pasan, 1 omitido** (E-09, solo en móvil). Incluye RF5-01..05 nuevos y toda la suite anterior: auth, campañas, contenido, iniciativa (E-07), ventanas (RF2-01..05), personajes (RF3), tiradas (RF4) y axe |
| V57 sobre `gm_test` | ✅ Aplicada al arrancar el backend de los E2E. Ninguna tabla perdió filas; el contenido oficial queda igual (1683 conjuros, 227 dotes). Las tablas que crecen (campañas, usuarios, reglas) son datos que crean los propios E2E |

La primera corrida de la suite dio 46 pasan, 3 fallan y 1 omitido. Los tres fallos estaban en el spec nuevo, no en la app:

- RF5-01 sumaba a la campaña un PJ creado sin `userId` (lo rechaza la regla de la Etapa 3), daba por cargadas las notas sin abrir su pestaña y no marcaba "Durante el combate".
- RF5-04: la ventana flotante tapaba el botón "Dejar la campaña".
- RF5-05: la lista de conjuros pide una búsqueda, y un clic previo a la hidratación se perdía.

Una corrida intermedia falló al compilar las fuentes de Google (Turbopack, `next/font/google`), un error de red que pasó solo al reintentar.

### 8.4 Encontrado en la prueba manual del usuario (resuelto)

Con una portada de Cloudinary, `next dev` mostraba "Image … is missing "loader" prop". En desarrollo, Turbopack no aplicaba `images.loaderFile` al bundle del navegador: el build de producción sí lo hacía, y ningún test usaba una imagen real. Se agregó `CloudImage` (`src/components/ui/CloudImage.tsx`, `next/image` con el loader de Cloudinary como prop) y se usa en los 5 lugares con imágenes.

Comprobado en el navegador sobre el servidor de desarrollo, en `/campanas` y `/campanas/2`, con la portada inyectada en la respuesta para no tocar datos. Además pasan PF-01b en Vitest (129 tests en total), lint, typecheck y build.

### 8.5 Incidente durante la etapa (resuelto)

El backend de desarrollo corre con Spring DevTools, que lo reinicia cuando cambian las clases compiladas. Al compilar para los tests, se reinició solo e intentó la **primera** versión de V57 (con el `DROP` y el `ADD` en un solo `ALTER`) sobre `goblinmaster`.

- MySQL la rechazó (error 1826) en la primera sentencia y no cambió nada: las tres FK seguían en `CASCADE`.
- Flyway dejó registrada la versión 57 como fallida y el siguiente arranque no validó.
- Se borró ese registro fallido (lo mismo que hace `flyway repair`), se corrigió la migración y se volvió a arrancar: V57 se aplicó bien y los conteos no cambiaron.
- `gm_test` no se vio afectada.

**Recomendación:** no compilar con el backend de desarrollo levantado mientras haya una migración nueva sin probar, o arrancarlo con `spring.devtools.restart.enabled=false`.

## 9. Problemas pendientes

1. **FK anteriores a la reforma con `CASCADE` del lado de la campaña:** `campaign_rules.campaign_id` (V25) y `session_xp_log.campaign_id` (V26). Quedaron fuera de V57 porque no son de la reforma. Alinearlas requiere una V58 igual a V57. **Decisión del usuario.**
2. **Sin tiempo real entre usuarios:** las tiradas de otros llegan con el refresco cada 10 s y las notas al recargar.
3. **Texto libre:** las etiquetas de las tiradas y los participantes de XP pueden nombrar un PNJ oculto. Depende de lo que escriba el director.
4. **`readOnly` en una ventana flotante:** si otra ventana archiva la campaña, la flotante lo nota al guardar (409) o al recargar, no al instante.
5. **Imagen del personaje:** no se probó contra Cloudinary real (los tests no suben imágenes).
6. **Flyway 11.7** avisa que no soporta oficialmente MySQL 8.4, aunque funciona (probado).
7. **S8:** el registro sigue revelando si un email existe (pendiente aceptado desde la auditoría).
8. **El validador del cuerpo corre antes que los permisos:** un ajeno que manda un cuerpo inválido recibe 400 en vez de 403. No revela nada de la campaña, pero conviene saberlo.

## 10. Recomendaciones

- Tiempo real con SSE o WebSocket para tiradas, notas y el estado de la campaña, en lugar del refresco periódico.
- Paginar la búsqueda de conjuros y otras listas grandes.
- Actualizar Flyway a una versión que soporte MySQL 8.4 antes de migrar la base.
- Unificar las rutas de contenido casero, hoy duplicadas en los controladores de conjuros y dotes.
- Las migraciones no son idempotentes: en producción, siempre con backup previo (`deploy/backup.sh`).
- Verificar el email al registrarse (cierra S8).
- Limpieza programada del historial de tiradas si crece demasiado.
- Decidir V58 (punto 1 de los pendientes).

## 11. No probado

- Subida de la imagen de un personaje a Cloudinary real.
- Navegadores distintos de Chromium (los E2E usan Chromium de escritorio y la emulación móvil de Playwright).
- Carga o concurrencia más allá de los dos guardados simultáneos del combate (EN-08).
- Login del segundo usuario de la base de desarrollo: no tengo su contraseña. Se probó con `testgoblin`.
