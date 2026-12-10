# Tesorería — Etapa A: migración y lógica monetaria

Fecha: 2026-12-10. Corresponde a los pasos 1 a 3 del pedido: análisis, entidades y migraciones, y lógica monetaria.

## Decisiones

| Tema | Decisión |
|---|---|
| Monedas | Se guardan como monedas físicas por denominación (PT, PO, PP, PC). No se normalizan hacia arriba: 15 PO siguen siendo 15 PO. |
| Decimales | Se convierten siempre hacia abajo: 175,5 PO dan 175 PO y 5 PP; 2,75 PT dan 2 PT, 7 PO y 5 PP. Si sobran decimales (1,55 PP), es un error y no se redondea. |
| Cambio de monedas | Hacia abajo es exacto. Hacia arriba solo se cambian unidades enteras y el resto queda en la moneda de origen. |
| Tiempo real | SSE (Etapa D). |
| Jugadores | Registran gastos e ingresos en su propio monedero y consultan sus movimientos. |

## Migración V58 (`V58__treasury.sql`)

| Tabla | Para qué |
|---|---|
| `wallets` | Un monedero. Puede ser de un personaje (`CHARACTER`, cuelga de `campaign_characters`, uno por personaje y campaña) o de una entidad (`ENTITY`, con nombre). Guarda `pt`, `po`, `pp`, `pc`, la visibilidad (`PRIVATE`/`PARTY`), los permisos de los jugadores sobre las entidades, `active` y `version`. |
| `wallet_movements` | La cabecera inmutable de cada operación: tipo, origen, destino, valor en cobre, monedas pedidas, quién la hizo, descripción, el movimiento que corrige y la clave de idempotencia con el hash del pedido. |
| `wallet_movement_entries` | Un asiento por monedero afectado: la variación de cada denominación y el saldo resultante. Una transferencia es un movimiento con dos asientos. |
| `treasury_settings` | Configuración por campaña. Por ahora, si los jugadores pueden transferir entre personajes. |

La base controla lo siguiente con CHECK:

- Ningún saldo puede ser negativo, y cada denominación tiene un tope de 10¹⁵.
- `amount_cp` tiene que coincidir con las monedas pedidas.
- Cada tipo de movimiento lleva la combinación de monederos que le corresponde. Por ejemplo, una transferencia no puede ir de un monedero a sí mismo.
- `delta_cp` tiene que coincidir con la variación de cada denominación.
- La clave de idempotencia es única por usuario.

Los diez casos se probaron con inserciones directas en una base descartable.

Todas las FK son `NO ACTION`, según la política del proyecto. Eso además permite usar esas columnas en los CHECK.

Compatibilidad: la migración no modifica ninguna tabla existente. Los monederos de los personajes se crean de forma perezosa al abrir la tesorería (Etapa B), así que las campañas existentes no necesitan datos nuevos.

### Inmutabilidad: sin triggers

El plan preveía triggers `BEFORE UPDATE/DELETE` para que la base misma impidiera editar el historial. **No es posible:** el usuario de la aplicación no tiene el privilegio `SUPER` y, con el binlog activo, MySQL rechaza `CREATE TRIGGER` (error 1419). Se probó en `gm_mysql`.

La garantía queda en el código (Etapa B): las entidades son `@Immutable`, y los repositorios solo permiten dar de alta y leer, sin métodos para editar ni borrar. No hay endpoints de edición ni de borrado.

Si se quiere la garantía en la base, hay dos opciones:

- Activar `log_bin_trust_function_creators=1` en MySQL. Habría que hacerlo en el compose de desarrollo, en el de producción y en Testcontainers.
- Revocarle `UPDATE` y `DELETE` sobre esas tablas al usuario de la aplicación. Exige que Flyway migre con otro usuario.

## Lógica monetaria (`treasury/money`)

Es Java puro, sin Spring, con aritmética entera y `Math.*Exact`. No usa `float` ni `double`. El texto que escribe el usuario se lee con `BigDecimal`.

| Clase | Qué hace |
|---|---|
| `Denomination` | `PT(1000, 3 decimales)`, `PO(100, 2)`, `PP(10, 1)`, `PC(1, 0)`. |
| `Coins` | Monedas por denominación: un saldo o un monto. Nunca es negativo; `toCopper()` da el valor y `expandDown()` reparte un valor hacia abajo. |
| `CoinDelta` | La variación con signo que se guarda en cada asiento. |
| `CoinAmountParser` | Pasa el texto a monedas: valida el formato, los decimales y los topes, y expande hacia abajo. |
| `PaymentCalculator` | Paga con vuelto: primero con las monedas pedidas, después con las demás de mayor a menor sin pasarse, y si todavía falta, rompe la moneda más chica que cubra el resto. |
| `CoinExchange` | Cambia monedas entre denominaciones. |
| `MoneyLimits` | 10¹⁵ monedas por denominación y 10¹⁵ PC por operación. No hay desbordamiento posible en un `long`. |
| `MoneyException` | Lleva una clave de error (`error.treasury.*`). El caso `insufficientFunds` responde 409; el resto, 400. |

Los mensajes están en `messages.properties` y `messages_en.properties`. Las abreviaturas de las monedas en inglés son `pp/gp/sp/cp`, con las claves `treasury.coin.*`.

## Pruebas

| Clase | Casos | Qué cubre |
|---|---|---|
| `CoinAmountParserTest` | TM-01..08 (18) | Los ejemplos del pedido, que los enteros no suben de denominación, la mezcla de denominaciones, los ceros a la derecha, los decimales de más, los formatos inválidos, el cero y los topes con números grandes. |
| `PaymentCalculatorTest` | TM-10..16 (7) | El pago exacto, el uso de monedas menores, el vuelto en cascada, los montos mixtos, los fondos justos e insuficientes, las cantidades grandes y una propiedad sobre 20.000 casos al azar: el valor se conserva, nunca queda un saldo negativo y el resultado es determinista. |
| `CoinExchangeTest` | TM-20..25 (6) | Todo el oro a cobre, todo el cobre a platino (con resto), cantidades parciales, errores, el tope del monedero y una propiedad sobre 10.000 casos al azar. |

Resultados:

- `./mvnw verify` con `MigrationUpgradeIT` y `SchemaConstraintsIT`: **136 unitarios** (105 anteriores y 31 nuevos) y 4 IT, sin fallos.
- `MigrationUpgradeIT` comprueba que las cuatro tablas nuevas quedan vacías después de migrar.
- V58 está aplicada en `goblinmaster` y el backend arranca con `ddl-auto=validate`.

## Lo que sigue (Etapa B)

- Entidades JPA.
- Monederos de personajes y de entidades.
- Ingresos, retiros, transferencias, cambios, ajustes y correcciones.
- Permisos (`TreasuryAccess`).
- Idempotencia.
- Bloqueo `SELECT … FOR UPDATE` en orden de id.
- `TreasuryIT`, `TreasuryPermissionIT` y `TreasuryConcurrencyIT`.
