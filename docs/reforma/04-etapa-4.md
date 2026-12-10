# Reforma: Etapa 4, sistema de tiradas y tiradas secretas

Estado: **implementada el 2026-12-08, espera la aprobación del usuario.**

## Decisiones del usuario

- **Sin campaña:** todas las tiradas las calcula el backend, también sin sesión. `POST /api/dice/roll` es público, no guarda estado y tiene un límite por IP. Con sesión, la tirada queda en el historial general de la cuenta; sin sesión, el historial queda solo en la pestaña.
- **En campaña:** los jugadores tiran tiradas públicas, con un PJ propio o sin personaje. El director tira públicas o secretas.
- **Fórmulas:** sumas de dados y números como base; quedarse con los mayores o los menores (`kh`/`kl`) como opción, porque hay sistemas sin ventaja. La interfaz no impone la ventaja. No hay dados que explotan ni volver a tirar.
- **Grupales:** fórmula base + el atributo numérico de cada personaje (por nombre) + **modificadores con nombre** que el director suma o resta a todos o a cada uno (por ejemplo `-5 distraído` y `+4 mascota atenta`). Las tiradas individuales también admiten modificadores con nombre.

## Auditoría previa

- No había nada de tiradas en el backend. La única tirada existente era la de iniciativa, con `Math.random` en el navegador (no cambia en esta etapa: es local del director).
- Se reutilizaron:
  - `CampaignAccessService`, para la pertenencia, el rol de director y la campaña activa;
  - el CSRF, que ya ignora las peticiones sin sesión: el `POST` anónimo funciona sin tocarlo;
  - la ventana deslizante de `AuthRateLimiter`, que pasó a `common/web/SlidingWindowRateLimiter` y ahora la usan los dos límites;
  - los atributos `NUMBER` de la Etapa 3, para las grupales;
  - el registro `TOOLS`, `ToolWindowPage` y `useCampaignParam` de la Etapa 2.

## Modelo (V56)

Una tirada grupal es **una operación con varios resultados**, así que son dos tablas:

- **`dice_rolls`**, la operación (también la individual):
  - `campaign_id` (NULL = general; FK con `ON DELETE CASCADE`), `created_by_user_id` (FK `SET NULL`), `kind` (`SINGLE`/`GROUP`), `visibility` (`PERSONAL`/`PUBLIC`/`SECRET`), `label` (la situación), `base_formula`, `attribute_name`, `encounter_round` y `created_at`.
  - `chk_dr_scope`: sin campaña ⇔ `PERSONAL` y `SINGLE`; con campaña ⇒ `PUBLIC` o `SECRET`.
  - Índices `(campaign_id, visibility, id)` para el historial de la mesa y `(created_by_user_id, campaign_id, id)` para el general y el filtro "Mías".
- **`dice_roll_results`**, un resultado por objetivo:
  - `position` (única por tirada, de 0 a 29), `character_id` (FK `SET NULL`), `target_name` (copia del nombre al momento de tirar), `formula` (la expresión completa que se tiró), `total`, `breakdown` (JSON escrito por Jackson) y `attribute_missing`.

**Por qué así:** el historial pagina por operación y nunca parte un grupo; si el personaje se borra o cambia de nombre, el historial conserva quién tiró.

## Motor de dados (`dice/engine`, sin Spring)

- **`DiceFormulaParser`:** descendente recursivo escrito a mano. No usa `eval`, `ScriptEngine` ni expresiones regulares que ejecuten la entrada.

  ```
  expr := term (('+' | '-') term)*        (el primero puede llevar signo)
  term := INT
        | [INT] ('d' | 'D') (INT | '%') [('kh' | 'kl') INT]
  ```

  Ignora espacios y tabulaciones. `d20` es `1d20` y `d%` es `d100`. Solo acepta dígitos ASCII. Cualquier otro carácter da 400, con la posición y un mensaje traducido.
- **Topes:**

  | Qué | Tope |
  |---|---|
  | Largo de la fórmula | 100 caracteres |
  | Términos | 20 |
  | Dados por término | 1 a 100 |
  | Dados en total | 200 |
  | Caras | 2 a 1000 |
  | Constantes | hasta 10 000 |
  | `kh`/`kl` | entre 1 y la cantidad de dados |
  | Modificadores | 10 por lista (para todos y por objetivo), valor de −10 000 a 10 000 |

- **`DiceRoller`:** recibe un `RandomGenerator`. En producción es un `SecureRandom` (bean en `DiceConfig`); en los tests, uno con semilla o una secuencia fija. Devuelve el total, la expresión y el desglose: en los dados, cada valor y cuáles se conservan; en las constantes y los modificadores, el valor y la etiqueta.

## Endpoints

| Método | Ruta | Quién | Qué hace |
|---|---|---|---|
| `POST` | `/api/dice/roll` | Público, 120 por minuto por IP | `{formula, modifiers[{label,value}], label}`. Con sesión guarda una tirada `PERSONAL` (201); sin sesión solo responde (200, `id` null) |
| `GET` | `/api/dice/rolls?limit&before` | 🔑 | Mi historial general |
| `DELETE` | `/api/dice/rolls` | 🔑 | Vacía mi historial general |
| `POST` | `/api/campaigns/{id}/rolls` | Miembro de una campaña activa | `{formula, modifiers, label, characterId?, visibility, inCombat}` |
| `POST` | `/api/campaigns/{id}/rolls/group` | Director de una campaña activa | `{formula, label, attributeName?, visibility, inCombat, modifiers[], targets[1..30]{characterId? \| name?, modifiers[]}}` |
| `GET` | `/api/campaigns/{id}/rolls?limit&before&filter` | Miembro | `filter` = `all`, `public`, `secret` (solo el director) o `mine` |
| `GET` | `/api/campaigns/{id}/rolls/{rollId}` | Miembro | Una tirada; una secreta da 404 a un jugador |

`limit` va de 1 a 50 (20 por defecto) y `before` es el id de la última tirada recibida. El límite por IP también se aplica a las tiradas de campaña.

## Permisos (todos en el backend)

- **Secretas:** se filtran **en la consulta** (`visibility in :visibilities`). Para un jugador la lista solo incluye `PUBLIC`, así que ni la fórmula, ni el total, ni la etiqueta, ni el desglose de una secreta se leen de la base. El GET por id responde 404, y `filter=secret` responde 403.
- **Jugadores:**
  - un `SECRET` da 403 y un `PERSONAL` da 400;
  - el `characterId` tiene que ser un personaje propio de la campaña. Con el de otro jugador o con un PNJ da 403, así que tampoco puede "descubrir" un PNJ oculto;
  - las grupales son solo del director (403).
- **Director:** cualquier personaje activo de la campaña, o ninguno.
- **PNJ ocultos:** en las respuestas para jugadores, el resultado de un PNJ que hoy está oculto sale sin nombre ni id (`hiddenCharacter: true`). Si el director lo muestra después, aparece con su nombre.
- **Atributos "solo para el director":** en una grupal **solo se usan si la tirada es secreta**. En una pública se ignoran y el objetivo queda con `attributeMissing`, para que el total no revele su valor. La interfaz lo avisa.
- **Otros casos:** campaña archivada 409 en las escrituras (el historial se sigue viendo); ajeno 403; anónimo 401 (salvo `POST /api/dice/roll`).
- **Baja de cuenta:** se borran las tiradas generales; las de campaña quedan sin autor.

## Frontend

- **Gestor (`components/dice/`):**
  - `DiceTool`: el gestor, en la página `/herramientas/tiradas`, en la ventana flotante y en `/ventana/tiradas`, con o sin `?campana=`.
  - `RollForm`: fórmula con dados rápidos (d4 a d100), situación, modificadores con nombre y, en campaña, el personaje, "Durante el combate" y, para el director, "Tirada secreta".
  - `GroupRollForm`: personajes por casillas, más nombres libres, con modificadores para todos y por objetivo.
  - `RollCard`: total, dados (los descartados, tachados), etiquetas, autor, fecha y hora, y los distintivos General, Pública, Secreta, Grupal y "Combate · ronda N".
  - `RollHistory`: filtros y "Cargar más".
- **Historial:**
  - Sin sesión: `sessionStorage` (`gm:tiradas:local`, últimas 50). Se borra al cerrar sesión.
  - Con sesión: el historial general de la cuenta, con "Vaciar historial".
  - En campaña: se refresca cada 10 s mientras la pestaña está visible.
  - Entre las ventanas del usuario: `BroadcastChannel("gm:tiradas")`, más un aviso dentro de la misma pestaña (la página y la ventana flotante abiertas a la vez).
- **Campaña:** "Herramientas de la campaña" ahora la ven también los jugadores, solo con el gestor de tiradas. La iniciativa sigue siendo del director.
- **Se sacaron los "Próximamente"** de tiradas: página, tarjetas, portada, ventana y textos.

## Cambios a decisiones anteriores

- **"Herramientas de la campaña"**, que en la Etapa 2 solo veía el director, ahora la ve toda la mesa. Los jugadores solo ven ahí el gestor de tiradas. Se ajustaron RF2-03, RF2-04 y RF2-05.
- **RF1-05** ya no espera "Próximamente" en `/herramientas/tiradas`: comprueba que el gestor funciona.

## Archivos

- **Backend:**
  - `db/migration/V56__dice_rolls.sql`;
  - `dice/`: `DiceRoll`, `DiceRollResult`, `RollKind`, `RollVisibility`, `DiceRollRepository`, `DiceRollService`, `DiceController`, `CampaignRollController`, `DiceRateLimiter`, `DiceConfig`, `dto/` y `engine/` (`DiceFormula`, `DiceFormulaParser`, `DiceFormulaException`, `DiceRoller`);
  - `common/web/SlidingWindowRateLimiter` (y `AuthRateLimiter`, que ahora lo usa);
  - `CampaignEncounterRepository.findRoundByCampaignId`;
  - `SecurityConfig` (`permitAll` para `POST /api/dice/roll`) y `AccountDeletionService`;
  - `messages*.properties`, `application*.properties`, `docs/variables-entorno.md` y `deploy/.env.production.example` (`RATE_LIMIT_DICE_PER_MINUTE`).
- **Frontend:**
  - `types/dice.ts`, `api/diceApi.ts`;
  - `lib/dice/localHistory.ts` y `lib/dice/channel.ts`;
  - `components/dice/*`;
  - `app/herramientas/tiradas/page.tsx`, `components/workspace/tools.tsx` y `ToolCards.tsx`, `components/home/Landing.tsx`, `components/campaigns/CampaignTools.tsx`;
  - `store/useAuthStore.ts` (borra el historial local), `messages/*.json` (namespace `dice`) y `playwright.config.ts`.

## Pruebas (ejecutadas el 2026-12-08)

### Seguridad

| Caso | Qué prueba |
|---|---|
| DE-03 | El parser rechaza `1d20;DROP TABLE users`, `Math.random()`, `2**3`, `${jndi:…}`, `<script>`, dígitos no ASCII, saltos de línea, `!`, `r`, paréntesis, `*` y `/` |
| DE-04 | Topes de dados, caras, `kh`/`kl`, constantes, largo, términos y números enormes |
| DE-08 | Topes de los modificadores |
| DR-02 | Fórmulas inválidas dan 400 con mensaje, también desde la API |
| DR-03 | El historial general es de cada usuario |
| DR-05 | Un jugador no recibe las secretas: ni en la lista, ni por id (404), ni con `filter=secret` (403); el JSON crudo no contiene la etiqueta, la fórmula ni la palabra `SECRET` |
| DR-06 | Un jugador no tira secretas, ni con el PJ de otro, ni con un PNJ, ni grupales |
| DR-08 | Un atributo "solo para el director" no se usa en una tirada pública |
| DR-09 | Un PNJ oculto sale anónimo para los jugadores, también en el JSON crudo |
| DR-11 | Ajeno 403, anónimo 401, campaña archivada 409 |
| DR-12 | Límite de tiradas por IP (429) y su ventana |
| DR-13 | La baja de cuenta borra las generales y deja sin autor las de campaña |
| RF4-02 | En el navegador: el jugador no ve la secreta ni las opciones del director, y la API le responde lo mismo |

### Funcionales

| Caso | Qué prueba |
|---|---|
| DE-01, DE-02 | Formas válidas y su forma normalizada |
| DE-05..07 | Suma, desglose, `kh`/`kl` con empates, signo negativo, rango de valores, todas las caras y determinismo con semilla |
| DR-01 | Sin sesión se tira y no se guarda |
| DR-04 | Una pública la ve toda la mesa |
| DR-07 | Grupal con atributo, modificadores para todos y por objetivo, `attributeMissing` y nombres libres |
| DR-10 | La ronda del combate |
| DR-11 | Paginación con `before` |
| DT-01..05 | Vitest: tarjeta, PNJ oculto, formularios (cuerpo del pedido), utilidades e historial local |
| RF4-01 | Sin sesión: página, ventana flotante y otra ventana, sincronizadas |
| RF4-02 | Secreta, pública y grupal con modificadores, y la tirada del jugador que le llega al director sola; axe sin violaciones |
| RF4-03 | Fórmula inválida en la interfaz |

### Resultados

- **Backend (`./mvnw verify`):** 104 casos unitarios (49 métodos) y 111 IT, sin fallos. Cobertura combinada: 85,0 % de líneas y 74,3 % de ramas; el paquete `dice`, 97,9 % y 93,6 %.
- **Frontend:** lint y `tsc` sin errores, 123 de Vitest, build correcto y 44 E2E + 1 omitido.
- V56 aplicada sobre la base de desarrollo (`gm_mysql`).

## Límites conocidos

- No hay tiempo real verdadero entre usuarios: los demás ven las tiradas con el refresco cada 10 s (las ventanas propias, al instante).
- No hay dados que explotan ni volver a tirar, por decisión.
- El historial no se recorta solo: crece con el uso. Si hiciera falta, se puede sumar una limpieza programada.
- La iniciativa sigue tirándose en el navegador: es una herramienta local del director y no se comparte.
- El límite de 120 tiradas por minuto es por IP: una mesa entera detrás de la misma IP lo comparte.
