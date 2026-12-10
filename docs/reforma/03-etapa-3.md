# Reforma: Etapa 3, PJ y PNJ genéricos con ficha, atributos y notas

Estado: **implementada el 2026-12-08, espera la aprobación del usuario.**

## Decisiones del usuario

- **Modelo:** se mantiene como estaba: un personaje puede estar en varias campañas (`campaign_characters`, N:M). Los usuarios también son jugadores: un jugador puede estar en muchas campañas a la vez, con uno o varios PJ, y hacerse otro PJ si lo necesita.
- **Notas (cinco visibilidades):**
  - del director, privadas;
  - para toda la mesa;
  - personales de un jugador, que el director no ve;
  - solo entre jugadores, sin el director;
  - entre un jugador y el director, sin los demás jugadores.
- **PNJ:** los jugadores ven solo los que el director marca como visibles.
- **Atributos:** cada atributo se puede marcar "solo para el director".

## Auditoría previa (lo que condicionó el diseño)

- `characters` ya existía con `user_id` (jugador), `created_by_user_id`, `is_npc`, `max_hp`, `base_initiative` y borrado lógico, y se vincula a campañas por `campaign_characters`. **Se amplió; no se creó una tabla nueva.**
- Como un personaje puede estar en varias campañas, todo lo que depende de la mesa (quién lo ve, los secretos del director, las notas) **se guarda por campaña**, y la ficha (raza, clase, descripción…) **se guarda en el personaje**.
- **Dos huecos de permisos que ya existían** y que con esta etapa pesaban más (se corrigieron; ver "Cambios a decisiones anteriores"):
  - un jugador podía crear un PNJ y sumarlo a la campaña de otro;
  - el jugador de un PJ podía reasignarlo o convertirlo en PNJ.
- La baja de cuenta anonimizaba los personajes, pero no había notas: hubo que decidir qué hacer con ellas.

## Modelo (V55)

| Tabla | Cambio |
|---|---|
| `characters` | Agrega `image_url`, `image_public_id`, `description`, `race`, `character_class`, `level` (0–100, CHECK), `affiliation`, `location`, `extra_info` y `updated_at`. Todo es opcional y vale en todas las campañas del personaje |
| `campaign_characters` | Agrega `visible_to_players` (por defecto `TRUE`, así los vínculos que ya existían no cambian). El servicio vincula los PNJ nuevos con `FALSE`. Solo cuenta para los PNJ: los PJ se ven siempre |
| `character_attributes` (nueva) | `character_id`, `campaign_id` (NULL = del personaje, se ve en todas sus campañas), `name`, `value` (texto), `value_type` (`TEXT`, `NUMBER`, `BOOLEAN`), `display_order`, `dm_only`, fechas. Un CHECK exige que los `dm_only` tengan campaña: **el secreto de un director nunca viaja a la campaña de otro director** |
| `character_notes` (nueva) | `campaign_id`, `character_id`, `author_user_id` (NULL si el autor se dio de baja), `title`, `content`, `visibility`, fechas. Índice por `(campaign_id, character_id, created_at)` |

Todas las FK nuevas hacia personajes y campañas son `ON DELETE CASCADE`, y la del autor es `SET NULL`.

## Permisos (todos en el backend)

Se resuelven en `characters/sheet/CharacterSheetService`, a partir de un contexto: quién mira, desde qué campaña, si es el director y si puede editar el personaje.

| Acción | Quién |
|---|---|
| Ver el personaje en la campaña | El director siempre. Los jugadores ven los PJ y los PNJ visibles; **un PNJ oculto responde 404** (no se revela que existe), tanto en la ficha como en las notas y en la lista |
| Editar la ficha y los atributos públicos | Quien lo creó, su jugador o el director de una campaña donde está |
| Reasignar el PJ o volverlo PNJ | Quien lo creó o el director (no su jugador) |
| Sumar un PNJ a la campaña | Solo el director |
| Mostrar u ocultar un PNJ | Solo el director |
| Atributos secretos | Solo el director de esa campaña (crearlos, verlos, editarlos y borrarlos). A un jugador ni siquiera le llegan en el JSON |
| Escribir notas | Cualquier miembro, con las visibilidades que le corresponden (tabla siguiente) |
| Editar una nota | Solo su autor |
| Borrar una nota | Su autor, o el director si la nota es de las que él puede leer (moderación) |
| Campaña archivada | Todo se lee (`readOnly: true`) y nada se escribe (409) |

### Visibilidad de las notas

| `visibility` | La escribe | La leen |
|---|---|---|
| `DM_PRIVATE` | el director | solo el director |
| `SHARED` | cualquiera | toda la mesa |
| `PERSONAL` | un jugador | solo su autor (el director no) |
| `PLAYERS` | un jugador | los jugadores (el director no) |
| `PLAYER_DM` | cualquiera | el autor, el director y el jugador del personaje; no los demás jugadores |

"Entre jugador y director" se interpretó así:
- **Si la escribe un jugador:** la leen él y el director. Si la nota es sobre el PJ de otro jugador, también la lee el dueño de ese PJ, porque es "su" personaje.
- **Si la escribe el director:** es para el jugador del personaje. Por eso el director no puede usarla con un PNJ ni con un PJ cuyo jugador no esté en la campaña (400).

El backend filtra antes de responder: la lista de notas **nunca** trae lo que el usuario no puede leer. Las acciones sobre una nota invisible responden 404, no 403, para no confirmar que existe.

## Endpoints

| Método | Ruta | Notas |
|---|---|---|
| `GET` | `/api/campaigns/{id}/characters` | Ahora trae jugador, imagen, raza, clase, nivel y `visibleToPlayers`, y a los jugadores no les llegan los PNJ ocultos. La consulta trae el jugador con `join fetch` (sin N+1; PF-02 sigue pasando) |
| `GET` | `/api/campaigns/{id}/characters/{characterId}` | Ficha vista desde la campaña, con atributos filtrados y permisos (`canEdit`, `viewerIsDm`, `readOnly`) |
| `PATCH` | `…/{characterId}/visibility` | `{visibleToPlayers}`; solo el director |
| `POST` `PATCH` `DELETE` | `…/{characterId}/attributes[/{attributeId}]` | `{name, value, valueType, displayOrder?, dmOnly}`; el valor se valida y se normaliza según el tipo (`"2,50"` → `2.5`, `TRUE` → `true`). Hasta 100 por personaje |
| `GET` `POST` `PATCH` `DELETE` | `…/{characterId}/notes[/{noteId}]` | `{title ≤150, content ≤10 000, visibility}`. Hasta 500 por personaje y campaña |
| `POST` | `/api/characters/{id}/image` | Multipart, igual que la portada de la campaña: valida los magic bytes, sube a Cloudinary y borra la imagen anterior |
| `POST` `PATCH` | `/api/characters` | Aceptan los campos de la ficha. El constructor viejo del DTO se mantiene para no romper llamadas existentes |

## Frontend

- **Ruta nueva:** `/campanas/[id]/personajes/[characterId]` (`ROUTES.campaignCharacter`). Queda bajo `/campanas`, así que el middleware ya pide sesión.
- **Ficha** (`components/characters/CharacterSheetView.tsx`):
  - **Encabezado:** avatar o inicial, distintivos (PJ/PNJ, jugador, "Tuyo", oculto o visible, archivada), raza · clase · nivel, y las acciones según los permisos que devuelve el backend: "Editar ficha", imagen y mostrar u ocultar.
  - **Pestañas:** "Ficha" (descripción, información adicional y datos), "Atributos" y "Notas".
- **`AttributesPanel`:** tarjetas con el valor según su tipo y un distintivo "Solo director" en los secretos. El formulario cambia el control según el tipo: texto, número o Sí/No. La casilla "Solo para el director" aparece solo para el director.
- **`NotesPanel`:** lista con autor, fecha, "editada" y el distintivo de visibilidad.
  - El formulario ofrece solo las visibilidades del rol (`lib/characters/noteVisibility.ts`), propone la más reservada por defecto y explica debajo quién va a leer la nota.
  - Es solo comodidad: el backend vuelve a validar.
- **Panel de personajes de la campaña:**
  - Cada nombre enlaza a la ficha, con avatar, resumen y distintivos ("Oculto para los jugadores" para el director, "Tuyo" para el jugador).
  - Los jugadores ven "Crear mi personaje": el formulario no les pide dueño y el PJ es suyo.
- **`CharacterFormModal`:** suma raza, clase, nivel, afiliación, ubicación, descripción e información adicional. Con `canAssign={false}` (jugador) no muestra "Pertenece a".
- **Kit de UI:**
  - Íconos `eyeOff` y `lock`.
  - Corrección en `Tabs`: con el `-mb-px` del borde activo, el `tablist` (`overflow-x-auto`) desbordaba 1 px hacia abajo. En Windows aparecía una barra de desplazamiento vertical y la pestaña activa podía quedar corrida. Ahora la línea base es una sombra interna y no hay desborde. Afecta a todas las pestañas de la app.

## Cambios a decisiones anteriores

Se explican acá porque modifican comportamiento que ya existía:

1. **Un jugador ya no puede sumar un PNJ a una campaña** (403 `error.character.npcOwnerOnly`). Antes podía crear un personaje sin jugador (que el backend trata como PNJ) y vincularlo a la campaña de otro. Ahora los PNJ son del director. El front ya mandaba el `userId` del jugador para sus PJ.
   - El test viejo `AccountDeletionIT.susPersonajesPasanAlDirector…` armaba el PJ del jugador sin `userId`. Se le agregó, y su intención (el PJ de quien se da de baja pasa al director) sigue cubierta.
2. **El jugador de un PJ no lo reasigna ni lo vuelve PNJ** (403 `error.character.reassignForbidden`). Sí edita su ficha.
3. **La lista de personajes de la campaña ya no es igual para todos:** a los jugadores no les llegan los PNJ ocultos.
4. **Baja de cuenta:** las notas `PERSONAL` del usuario se borran (solo las leía él) y las demás quedan con `author_user_id = NULL` ("Cuenta eliminada").

## Archivos

**Backend**
- Nuevos:
  - Migración: `db/migration/V55__character_sheets.sql`.
  - `characters/sheet/`: `AttributeValueType`, `NoteVisibility`, `CharacterAttribute`, `CharacterNote`, sus repositorios, `CharacterSheetService`, `CharacterSheetController` y `dto/` (`AttributeRequest`/`Response`, `NoteRequest`/`Response`, `CharacterSheetResponse`, `CharacterVisibilityRequest`).
  - Tests: `CharacterSheetIT` y `AttributeValueTest`.
- Modificados:
  - Entidades y DTOs: `Character` (ficha y `@PrePersist`/`@PreUpdate`), `CampaignCharacter` (`visibleToPlayers`), `CharacterCreateRequest`, `CharacterResponse`, `CampaignCharacterResponse`.
  - Servicios y controlador: `CharacterService` (ficha, imagen, PNJ solo del director, sin reasignar), `CharacterController` (imagen), `CampaignService` (lista filtrada), `AccountDeletionService` (notas).
  - Repositorio: `CampaignCharacterRepository` (`join fetch` del jugador).
  - Mensajes: `messages*.properties`.
  - Tests: `AccountDeletionIT`, `EncounterIT` (solo nombres).

**Frontend**
- Nuevos:
  - Datos y helpers: `api/characterSheetApi.ts`, `lib/characters/noteVisibility.ts`.
  - Componentes: `components/characters/` (`CharacterSheetView`, `AttributesPanel`, `NotesPanel`, `CharacterAvatar`).
  - Página: `app/campanas/[id]/personajes/[characterId]/page.tsx`.
  - Tests: `noteVisibility.test.ts`, `CharacterSheet.test.tsx`, `e2e/personajes.spec.ts`.
- Modificados:
  - Datos y rutas: `types/characters.ts`, `api/imageUpload.ts` (`uploadCharacterImage`), `lib/routes.ts` (y su test).
  - Componentes: `CharactersPanel`, `CharacterFormModal`, `app/campanas/[id]/page.tsx`, `ui/Icon.tsx`, `ui/Tabs.tsx`.
  - Textos: `messages/es.json` y `en.json` (namespace nuevo `characterSheet`, más claves en `characters` y `characterForm`; se quitaron `readOnly` y `readOnlyNote`, que ya no se usan).
  - Tests: `campaignCombat.test.ts` (solo nombres).

## Pruebas (ejecutadas el 2026-12-08)

| Qué | Resultado |
|---|---|
| `./mvnw verify` (Testcontainers, base vacía con V1–V55) | ✅ **39 unitarios + 99 de integración, 0 fallos**. Nuevos: `CharacterSheetIT` CS-01..08 y `AttributeValueTest` CS-U1. Cobertura combinada **83,0 % de líneas y 69,1 % de ramas** (Etapa 2: 81,5 % y 64,8 %) |
| V55 sobre la base de desarrollo (`goblinmaster`, con datos) | ✅ Esquema en versión 55, validado por Hibernate al arrancar |
| `npm test` (Vitest) | ✅ **118 tests en 24 archivos, 0 fallos** (RT-07, NT-01..03 y CS-F1..F4 nuevos) |
| `npm run lint` / `typecheck` / `build` | ✅ Sin errores (build con `NEXT_DIST_DIR=.next-build`) |
| `npm run test:e2e` (`E2E_API_PORT=8082`) | ✅ **41 pasan, 1 omitido** (E-09 solo en mobile), RF3-01..02 incluidos, axe sin violaciones en la ficha |
| Revisión manual en el navegador (3002) | ✅ Ficha, atributos (con un secreto) y notas como director; con eso apareció el desborde de `Tabs`, corregido |

Fallos encontrados por las pruebas y corregidos:
- **`AccountDeletionIT`:** fallaba con la regla nueva de PNJ. El test creaba el PJ de un jugador sin `userId`. Ver "Cambios a decisiones anteriores".
- **Lint:** marcaba 7948 problemas porque leía la salida del build en `.next-build`. Esa carpeta ahora está ignorada en ESLint y en `.gitignore`.

## Límites conocidos

- **Notas sin tiempo real:** una nota nueva de otro usuario aparece al recargar o al volver a abrir la pestaña. No hay sincronización en vivo (como la de `BroadcastChannel` del combate), porque esa sincroniza ventanas de un mismo usuario, no usuarios distintos.
- **Orden de los atributos:** la API acepta `displayOrder`, pero la interfaz todavía no permite reordenar. Los nuevos van al final.
- **Imagen del personaje:** comparte el código de subida (magic bytes y Cloudinary) con la portada y el avatar, pero **no se probó contra Cloudinary real** en esta etapa. Los tests no suben imágenes.
- **`PLAYER_DM` acompaña al personaje:** si el director reasigna un PJ a otro jugador, el nuevo jugador pasa a leer las notas `PLAYER_DM` sobre ese personaje, y el anterior deja de leer las que no escribió él. Es coherente con "el jugador del personaje", pero conviene saberlo.
- **El contador de notas** de la pestaña aparece después de abrirla una vez. La ficha no pide las notas hasta que hacen falta.
- **Quitar un PJ de la campaña** sigue siendo solo del director, como antes: el jugador no tiene un botón para sacar su personaje.
