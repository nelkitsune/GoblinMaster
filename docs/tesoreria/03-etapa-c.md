# Tesorería — Etapa C: interfaz

Fecha: 2026-12-10. Es el front de la tesorería sobre la API de la Etapa B. El backend no cambió. Todavía no hay tiempo real (Etapa D): los saldos se actualizan al operar o al recargar.

## Dónde está

- **Pestaña "Tesorería"** en `/campanas/[id]` (`?tab=tesoreria`), entre Personajes y Experiencia. La ven el director y los jugadores.
- **Vista de un monedero** en `/campanas/[id]/tesoreria/[walletId]` (`ROUTES.campaignWallet`). Solo abre si quien mira puede ver el saldo; si no, muestra "Monedero no disponible".

## Archivos nuevos (`globinMasterFront/src`)

| Archivo | Qué hace |
|---|---|
| `types/treasury.ts` | Los tipos de los DTOs de `treasury/dto`. |
| `api/treasuryApi.ts` | Las llamadas a `/api/campaigns/{id}/treasury`. `newIdempotencyKey()` usa `crypto.randomUUID()`. `executeMovement` devuelve `replayed` cuando el backend responde 200 (la clave ya existía). |
| `lib/treasury/coins.ts` | Validación mientras se escribe (formato y decimales por moneda) y el equivalente en oro exacto con BigInt. |
| `lib/treasury/operations.ts` | Qué operaciones ofrecer desde cada monedero y cómo armar el pedido de cada una. Es lógica pura y el backend la vuelve a validar. |
| `components/treasury/CoinDisplay.tsx` | Las monedas tal como están guardadas (`175 PO · 5 PP`), con signo en las variaciones, y `GoldEquivalent` ("Equivale a 175,5 PO"). |
| `components/treasury/CoinAmountInput.tsx` | Un campo por moneda, con decimales. |
| `components/treasury/MovementDialog.tsx` | El formulario de operación, con la vista previa del servidor. |
| `components/treasury/EntityWalletDialog.tsx` | Crear o editar un fondo compartido. |
| `components/treasury/CorrectionDialog.tsx` | La corrección de un movimiento. |
| `components/treasury/MovementHistory.tsx` | El historial con filtros y "Ver más". |
| `components/treasury/WalletCard.tsx`, `WalletBadges.tsx` | La tarjeta de cada monedero y sus etiquetas. |
| `components/treasury/TreasuryPanel.tsx` | La pestaña. |
| `components/treasury/WalletView.tsx` y `app/campanas/[id]/tesoreria/[walletId]/page.tsx` | La vista de un monedero. |
| `test/treasuryFixtures.ts` y tres archivos de tests | Ver "Pruebas". |

**Archivos modificados:**

- `lib/routes.ts`: `CampaignTab` suma `"tesoreria"` y se agrega `ROUTES.campaignWallet`.
- `app/campanas/[id]/page.tsx`: la pestaña nueva. El panel se monta solo cuando la pestaña está activa, para no pedir la tesorería si no se abre.
- `components/ui/Icon.tsx`: cuatro íconos nuevos (`coins`, `arrowRightLeft`, `minus` y `undo`).
- `messages/es.json` y `messages/en.json`: el espacio `treasury` (168 claves, las mismas en los dos) y `campaigns.tabs.treasury`. En inglés las monedas son `pp`, `gp`, `sp` y `cp`.

## Cómo funciona

**Pestaña.**

- Arriba, el total que quien mira puede ver y su equivalente en oro.
- El director tiene además el interruptor "Transferencias entre jugadores".
- Después, los monederos de los personajes y los fondos compartidos, en tarjetas:
  - Un saldo que no se puede ver aparece como "Saldo privado".
  - Los PNJ ocultos no aparecen (el backend no los manda).
- Al final, el historial de toda la campaña.

**Operaciones**, desde la tarjeta o desde la vista del monedero:

| Operación | Quién |
|---|---|
| Registrar un ingreso, registrar un gasto, cambiar monedas | El director en cualquier monedero; el jugador en los suyos |
| Enviar a otro monedero | Los destinos son los `transferTargets` del resumen. Si un jugador saca de un fondo, solo puede mandarlo a un personaje suyo |
| Recibir de otro monedero | Al jugador, desde la vista de un fondo, le aparece como "Aportar al fondo" (el origen es uno de sus monederos). Desde su monedero, como "Recibir de otro monedero" (el origen es un fondo que permite retiros) |
| Ajuste: sumar o restar | Solo el director |

**Vista previa y confirmación.**

- Mientras se escribe, el diálogo pide `POST /movements/preview` (a los 350 ms de la última tecla) y muestra cómo queda cada monedero: la variación por moneda y el saldo resultante. Por ejemplo, retirar 5 PC con 5 PP muestra −1 PP, +5 PC.
- "Confirmar" se habilita solo cuando la vista previa corresponde a lo que está escrito y salió bien. Si el backend la rechaza (por ejemplo, porque no alcanza el dinero), se muestra su mensaje y no se puede confirmar.

**Idempotencia.**

- La clave se genera por pedido: si el usuario reintenta el mismo pedido (por un error de red), va la misma clave y el backend no lo registra dos veces. Avisa "Esa operación ya estaba registrada".
- Si cambia algo del formulario, se genera una clave nueva. Así nunca se reusa una clave con otro pedido, que el backend rechazaría con 409.
- La corrección sigue la misma regla.

**Monedero.**

- Saldo grande, equivalente en oro y etiquetas.
- El dueño del personaje (o el director) elige quién ve el saldo: "Privado: el dueño y el director" o "Todo el grupo".
- En un fondo, el director puede editarlo, archivarlo (con confirmación) o restaurarlo.
- Un monedero congelado o un fondo archivado muestra un aviso y no ofrece operaciones.
- El historial queda fijo en ese monedero. Si quien mira ve el saldo pero no el historial (el saldo `PARTY` de otro jugador), se lo explica.

**Historial.**

- Filtros por tipo, monedero (solo en la pestaña) y fechas. "Hasta" incluye ese día: se manda el inicio del día siguiente, porque el backend toma `to` como límite exclusivo.
- Cada movimiento muestra:
  - el tipo y el número, el recorrido (origen → destino) y la cantidad;
  - en un cambio, lo que se entregó → lo que se recibió;
  - el detalle;
  - cómo quedó cada monedero que quien mira puede ver;
  - quién lo registró ("vos", el usuario o "un usuario dado de baja");
  - las etiquetas "Corregido por #n" y "Corrige el #n".
- Un PNJ oculto aparece como "Alguien desconocido".
- El director tiene "Corregir" en los movimientos que se pueden corregir.
- "Ver más" pagina por cursor (`before`), de a 20.

## Decisiones tomadas durante la implementación

- **El equivalente en oro se calcula con BigInt desde las monedas**, no con `totalCp`. Un monedero puede tener hasta 10¹⁵ de cada moneda, y 10¹⁵ PT son 10¹⁸ PC: ese número pasa el entero seguro de JavaScript y `totalCp` llegaría redondeado. Las cantidades de cada moneda (hasta 10¹⁵) sí son exactas.
- **El front no calcula vueltos ni cambios.** Solo valida el formato mientras se escribe. El resultado lo da siempre la vista previa del servidor, con el mismo código que la operación real.
- **Los BigInt se crean con `BigInt(…)`, no con literales `100n`.** El `tsconfig` apunta a una versión anterior a ES2020 y no se cambió por esto.
- **Las tarjetas muestran los atajos Ingreso y Gasto, y "Más…"** abre el diálogo, donde se elige cualquier operación. Si el monedero no admite ingreso ni gasto (un fondo, para un jugador), la tarjeta muestra cada acción con su nombre. Ese caso apareció en la prueba manual: antes solo decía "Más…".

## Pruebas

Las matrices están en `globinMasterFront/docs/testing.md` (TF-01..05, TF-10..16 y TF-20..25).

| Archivo | Casos |
|---|---|
| `lib/treasury/coins.test.ts` | TF-01..05 |
| `lib/treasury/operations.test.ts` | TF-10..16 |
| `components/treasury/Treasury.test.tsx` | TF-20..25 |

Resultados:

- `npm test`: **147 tests en 30 archivos** (18 nuevos), sin fallos.
- `npm run lint`, `npm run typecheck` y `npm run build` (con `NEXT_DIST_DIR=.next-build`): sin errores.
- **Prueba manual en el navegador**, con el backend de desarrollo, como director y como jugadora:
  - Ingreso de 175,5 PO → 175 PO y 5 PP.
  - Fondo nuevo y transferencia de 7 PC desde Brena → rompe una moneda de plata (−1 PP, +3 PC).
  - Como jugadora: el PNJ oculto no aparece; cambiar todas las PP por PC (4 PP → 40 PC, el oro no se toca); saldo visible para el grupo; aporte de 3 PC al fondo.
  - Sin errores ni avisos en la consola.
- **axe** (WCAG 2.1 AA y buenas prácticas) en la pestaña, el diálogo y la vista del monedero, a 390 px de ancho: sin violaciones.
- Quedó en `goblinmaster` la campaña "Mesa de tesorería" (id 5), con el usuario `jugadora.prueba@example.com` / `Prueba1234!`, para revisarla. Se puede archivar.

El E2E de la tesorería (`e2e/tesoreria.spec.ts`) queda para la Etapa E, como estaba planeado.

## Lo que sigue (Etapa D)

Tiempo real con SSE: `GET /treasury/stream`, eventos después del commit y solo con lo que cada usuario puede ver, y el hook `useTreasuryStream`, que consulta cada 30 s si la conexión falla.
