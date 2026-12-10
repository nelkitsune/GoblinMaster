# Tesorería de campaña — Informe final (Etapa E)

Fecha: 2026-12-10. Cierra el trabajo de la tesorería: cinco etapas (A–E) y la ampliación de los robos del director, cada una aprobada por el usuario antes de seguir.

## Qué se construyó

Cada campaña tiene una **tesorería**:

- **Monederos:** uno por personaje (PJ o PNJ) y fondos compartidos (el fondo del grupo, un cofre, una deuda).
- **Monedas:** se guardan **físicas por denominación**, nunca se normalizan hacia arriba. Los decimales bajan a las monedas menores, y un pago sin el cambio justo se hace con vuelto.
- **Operaciones:** ingreso, gasto, transferencia, cambio de monedas, ajuste del director y robo del director.
- **Historial:** inmutable. Los errores se deshacen con una corrección.
- **Tiempo real:** todo se actualiza en vivo entre los participantes, cada uno con lo que puede ver.

| Etapa | Informe | Contenido |
|---|---|---|
| A | `01-etapa-a.md` | V58 y la lógica monetaria en Java puro (`treasury/money`) |
| B | `02-etapa-b.md` | Monederos, movimientos, permisos, idempotencia y concurrencia |
| C | `03-etapa-c.md` | La interfaz: pestaña, vista del monedero, diálogos e historial |
| Ampliación | `04-robos.md` | Robos ocultos del director (V59) |
| D | `05-etapa-d.md` | Tiempo real con SSE |
| E | este informe | E2E, prueba en el compose de producción, READMEs y cierre |

## Decisiones del usuario

- **Monedas físicas por denominación:** 15 PO siguen siendo 15 PO. 175,5 PO son 175 PO y 5 PP.
- **Cambio de monedas:** el jugador puede cambiar sus monedas (por ejemplo, todo el oro a cobre, o todo el cobre a platino, con resto).
- **Jugadores:** registran gastos e ingresos en su propio monedero.
- **Transferencias entre jugadores:** las activa el director con un interruptor de la campaña. Nadie puede sacar dinero del monedero de otro.
- **Robos del director:**
  - El robo queda registrado, pero oculto al jugador, hasta que el director lo revela.
  - El destino lo elige el director: un PNJ, otro monedero o nadie.
  - Percepción opcional: el director escribe la CD y el resultado.
  - Si el jugador se da cuenta, el director concreta o frustra el robo.
- **Tiempo real con SSE.**

## Base de datos

| Migración | Contenido |
|---|---|
| V58 | `wallets`, `wallet_movements`, `wallet_movement_entries` y `treasury_settings`, con CHECK de saldos, montos y forma de cada tipo |
| V59 | Tipo `THEFT`, columnas de ocultamiento y de la tirada, y `wallet_movement_reveals` |

Las dos se probaron en una base descartable, en `goblinmaster`, en `gm_test` (al correr los E2E), en Testcontainers (todas las migraciones desde cero y `MigrationUpgradeIT`, que migra de V52 con datos) y en el compose de producción.

## Garantías

| Garantía | Cómo |
|---|---|
| El dinero no se crea ni se pierde por error | Montos en `BIGINT` y `BigDecimal`, sin `float`. La base controla con CHECK que los saldos no sean negativos, que los montos cuadren y que cada asiento sume su variación. La suma de los asientos de cada monedero es su saldo (`assertLedgerMatches` en los IT) |
| Sin carreras | Cada operación bloquea sus monederos (`SELECT … FOR UPDATE`, en orden de id), en `READ_COMMITTED`. TC-01..03 lo prueban: 200 retiros a la vez, 100 transferencias cruzadas y la misma clave 10 veces |
| Sin duplicados | `Idempotency-Key` obligatoria, única por usuario y con el hash del pedido |
| Historial inmutable | Entidades `@Immutable` y repositorios sin métodos de edición. Revelar agrega una fila; corregir crea un movimiento nuevo |
| Cada uno ve lo suyo | `TreasuryAccess` concentra las reglas. Los movimientos ocultos se filtran en la consulta. El stream filtra por suscriptor y solo manda ids |
| El robo oculto no se filtra | No aparece en el historial del jugador, ni por API ni por SSE (sin id del movimiento ni monedero del PNJ oculto), y no hay avisos en pantalla. TT-01, TS-03, TS-09 y TE-03 lo prueban |

## Pruebas

| Capa | Archivos | Resultado final |
|---|---|---|
| Unitarios del backend | `treasury/money` (TM-01..25) y el resto | **136**, sin fallos |
| Integración del backend | `TreasuryIT`, `TreasuryPermissionIT`, `TreasuryConcurrencyIT`, `TreasuryTheftIT`, `TreasuryStreamIT` y los anteriores | **176**, sin fallos. Cobertura combinada: 90,7 % de líneas y 80,4 % de ramas; `treasury`, 98,1 % y 89,7 % |
| Vitest | `lib/treasury/*`, `components/treasury/Treasury.test.tsx`, `hooks/useTreasuryStream.test.tsx` | **159**, sin fallos (TF-01..36) |
| E2E | `e2e/tesoreria.spec.ts` (TE-01..05) y la suite completa | **55 pasan, 1 omitido** (E-09, que solo corre en mobile) |
| Accesibilidad | axe en los E2E (TE-03 y TE-05) y a mano en cada etapa | Sin violaciones |

Las matrices completas están en `GoblinMaster/docs/testing.md` (2.7.2: TM, TR, TP, TC, TT y TS) y en `globinMasterFront/docs/testing.md` (TF y TE).

**Los E2E de la Etapa E** corren con dos sesiones (director y jugadora) en contextos separados del navegador:

| ID | Qué prueba |
|---|---|
| TE-01 | Un ingreso con decimales desde la interfaz. La jugadora lo ve en vivo. |
| TE-02 | La jugadora aporta al fondo del grupo, con vuelto. El director lo ve en vivo. |
| TE-03 | Robo oculto con tirada. La jugadora ve bajar su saldo sin el movimiento ni el nombre del PNJ. Al revelarlo, le aparece en vivo, anónimo y sin la tirada. |
| TE-04 | La jugadora se percata. "Frustrar" no registra nada; "Concretar" lo deja visible. |
| TE-05 | La tesorería en un teléfono, con axe. El jugador no tiene ajustes ni robos. |

**Compose de producción** (proyecto aparte `gm_prodtest`, `DOMAIN=localhost`, `HTTPS_PORT=8443`, después `down -v`):

1. Las cuatro imágenes compilan.
2. Flyway aplica hasta V59 sobre una base vacía.
3. El stream pasa por Caddy sin comprimir (`no-transform`), con `Via: 1.1 Caddy`, y el evento llega en el momento.
4. En el navegador, con HTTP/2 y la CSP de producción, la jugadora ve "En vivo" y un ingreso del director le aparece en ~0,8 s.

## Problemas encontrados y corregidos en el camino

| Etapa | Problema | Arreglo |
|---|---|---|
| C | La jugadora veía solo "Más…" en la tarjeta de un fondo | La tarjeta muestra cada acción con su nombre |
| Robos | Un CHECK con `NULL BETWEEN …` dejaba pasar una tirada a medias (un CHECK que da NULL se cumple) | `IS NOT NULL` explícito en V59, antes de aplicarla |
| D | El proxy de Next comprimía el stream con gzip y el navegador no recibía nada (curl sin gzip no lo mostraba) | `Cache-Control: no-transform`, verificado en TS-01 |
| D | Con un efecto, el historial mostraba un instante sin dos movimientos al recargar | El ajuste se hace durante el render |
| D | TT06 contaba todas las filas de una tabla y falló cuando otro IT escribió en ella | El conteo se acota a los ids del test |
| E | El build de Next falló una vez por una respuesta de Google Fonts (`/l/font?kit=…`) | Fue pasajero; ver pendientes |

## Pendientes y límites conocidos

- **Varias instancias del backend:** las conexiones SSE viven en memoria. Con más de una instancia haría falta un canal compartido (Redis pub/sub) o fijar la sesión a una instancia.
- **Fuentes de Google en el build:** `next/font/google` descarga las fuentes al compilar, y una respuesta rara de Google hizo fallar un build. Si vuelve a pasar en CI, conviene alojar las fuentes en el proyecto (`next/font/local`).
- **Correcciones en páginas viejas:** al recargar en vivo solo se pide la primera página del historial. La etiqueta "Corregido por #n" de un movimiento ya cargado con "Ver más" se ve al recargar la página.
- **Baja de un personaje:** dar de baja un personaje (en todas sus campañas) no avisa por SSE. Se ve con el próximo evento o al recargar. Quitarlo de una campaña sí avisa.
- **Revocación de sesión:** una sesión revocada sigue recibiendo eventos (solo ids) hasta que la conexión vence, como mucho 15 minutos (`app.treasury.stream.timeout-ms`).

## Documentación actualizada

- `GoblinMaster/README.md` y `README.en.md`: la funcionalidad, el paquete `treasury`, el modelo, los endpoints, V58–V59 y la nota de producción sobre SSE.
- `globinMasterFront/README.md` y `README.en.md`: la funcionalidad, las rutas, la tesorería, la estructura y el hook.
- `docs/testing.md` de los dos proyectos y `CLAUDE.md`.
