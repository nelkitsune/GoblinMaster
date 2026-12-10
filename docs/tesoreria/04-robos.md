# Tesorería — Ampliación de la Etapa C: robos ocultos del director

Fecha: 2026-12-10. Va entre la Etapa C (interfaz) y la D (SSE).

## Pedido y decisiones

Al revisar la Etapa C, el usuario pidió dos cosas:

1. **Que un jugador pueda transferir a otro sin poder retirarle.** Se deja como estaba. El interruptor de campaña "Transferencias entre jugadores" ya lo cubre, y ningún jugador puede sacar dinero del monedero de otro: el backend lo bloquea.
2. **Que el director pueda sacar dinero de un monedero sin dejar rastro**, por ejemplo cuando roba un PNJ. Decisiones:
   - **Rastro:** el robo queda registrado, pero **oculto para el jugador**. El jugador ve que su saldo bajó, pero no el movimiento. El director lo ve marcado y puede revelarlo. La tesorería sigue siendo auditable.
   - **Destino:** lo elige el director: un PNJ (el ladrón), otro monedero o nadie (el dinero desaparece).
   - **Percepción:** opcional. El director escribe la CD del ladrón y el resultado que sacó el jugador en la mesa. Si el resultado iguala o supera la CD, el jugador se da cuenta.
   - **Si se da cuenta:** el director decide en el momento. "Concretar robo" lo registra visible; "Frustrar robo" no registra nada.

## Backend

**V59 (`V59__treasury_theft.sql`)**

- `wallet_movements`:
  - Tipo `THEFT`. Siempre tiene origen; el destino es opcional y distinto del origen.
  - Columnas `concealed`, `theft_dc`, `theft_perception` y `theft_noticed`.
- CHECK nuevos:
  - `chk_wm_theft_shape`: `theft_noticed` existe solo en un robo.
  - `chk_wm_theft_roll`: la CD y el resultado van juntos, de 0 a 999, y solo en un robo.
  - `chk_wm_concealed`: solo puede estar oculto un robo que el jugador no notó, o una corrección.
- Tabla `wallet_movement_reveals`: una fila por movimiento revelado, con quién y cuándo. Revelar no edita el movimiento, que sigue siendo inmutable.

> En MySQL, un CHECK cuyo resultado es NULL se cumple. Por eso los CHECK piden `IS NOT NULL` explícito: sin eso, `NULL BETWEEN 0 AND 999` dejaba pasar una tirada a medias. Lo detectó TT-11.

**Código** (paquete `treasury`)

- El robo lo usa solo el director; los jugadores reciben 403.
- `MovementRequest.perception {dc, result}` es opcional:
  - El backend calcula `noticed = result >= dc`. Sin tirada, `noticed = false`.
  - El robo queda oculto si `noticed` es falso.
  - La tirada entra en el hash de idempotencia.
- **Montos:** el origen paga con vuelto, igual que en un gasto, y el destino recibe las monedas pedidas.
- **Corrección:** si el robo sigue oculto, la corrección también nace oculta. Así el jugador no ve volver un dinero que nunca vio salir.
- **`POST /movements/{id}/reveal`** (solo el director, con la campaña activa):
  - Revela el robo y su corrección.
  - Si se lo llama sobre la corrección, revela también el robo.
  - Revelar algo ya revelado devuelve 200 sin cambios.
  - Sobre un movimiento que no estaba oculto, responde 409 `error.treasury.notConcealed`.
- **El filtro para los jugadores está en la consulta** (`WalletMovementRepository.findPage`): un movimiento oculto y sin revelar no sale de la base.
- **`MovementResponse`** suma:
  - `concealed`: solo para el director.
  - `revealedAt`.
  - `theft {dc, perception, noticed}`: solo para el director. El jugador ve el robo como "Robo", sin la tirada; si el ladrón es un PNJ oculto, aparece como "Alguien desconocido".
- **`PreviewResponse`** suma `noticed`.
- **Mensajes nuevos** en es/en: `error.treasury.notConcealed`, `error.treasury.perceptionOnlyTheft` y `validation.treasury.perception.*`.

## Front

- **Cómo se abre:** "Robar" aparece en el menú de operaciones del director (diálogo "Más…" de la tarjeta) y como botón en la vista del monedero. Solo está en los monederos de personaje con monedas. Abre `components/treasury/TheftDialog.tsx`.
- **El diálogo tiene:**
  - Cantidad y destino: primero los PNJ, después los fondos y los demás personajes, al final "Nadie (el dinero desaparece)".
  - Detalle.
  - La casilla "Tirar Percepción", que muestra la CD y el resultado.
  - La vista previa del servidor, con "Se da cuenta (17 ≥ 15)", "No se da cuenta" o "Sin tirada".
- **Botones del diálogo:**
  - Si el jugador no se da cuenta: "Robar (oculto)".
  - Si se da cuenta: "Concretar robo (lo va a ver)" o "Frustrar robo". "Frustrar" no llama a la API.
- **Historial:** ícono propio. El director ve la etiqueta "Oculto al jugador", la línea "CD 15 · Percepción 12 · no se dio cuenta" (o "Sin tirada") y "Revelar", con confirmación. Un robo revelado lleva la etiqueta "Revelado".
- **Textos:** `treasury.theft.*`, `treasury.history.*` (revelar y tirada), `treasury.types.THEFT` y `treasury.modes.THEFT`, iguales en es y en.

## Pruebas

**Backend**

- `TreasuryTheftIT`: TT-01..11. La matriz está en `docs/testing.md` (2.7.2).
- `MigrationUpgradeIT` suma la tabla nueva.

**Front**

- TF-17..18 en `operations.test.ts`.
- TF-26..28 en `Treasury.test.tsx`.

**Resultados**

- `./mvnw verify`: **136 unitarios + 166 IT**, sin fallos. Cobertura combinada: 90,5 % de líneas y 80,1 % de ramas; `treasury`, 98,4 % y 89,3 %.
- V59 aplicada en `goblinmaster`: el backend arranca y `ddl-auto=validate` pasa. En `gm_test` se aplica cuando corran los E2E.
- Front: `npm test` (**152 tests**), `lint`, `typecheck` y `build`, sin errores.

**Prueba manual** (campaña "Mesa de tesorería", id 5):

1. El director roba 2 PO a Brena sin tirada, hacia el Prestamista. Brena baja a 173 PO y el historial del director muestra "Oculto al jugador".
2. La jugadora no ve el robo #9 en su historial.
3. El director lo revela y la jugadora pasa a verlo.
4. Robo de 1 PO con CD 15 y Percepción 17: "Se da cuenta".
   - "Frustrar robo" no registró nada.
   - "Concretar" registró el #10. La jugadora lo ve como "Brena → Alguien desconocido", sin la tirada y sin "Revelar".
5. axe sobre el diálogo: sin violaciones. Consola: sin errores.

## Para la Etapa D (SSE)

Un robo oculto no debe mandarle al jugador el id del movimiento: solo el aviso de que cambió su saldo.
