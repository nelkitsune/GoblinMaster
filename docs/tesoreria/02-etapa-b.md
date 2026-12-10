# Tesorería — Etapa B: monederos, movimientos, permisos, idempotencia y concurrencia

Fecha: 2026-12-10. Corresponde a los pasos 4 a 6 del pedido. Es el backend completo de la tesorería. No incluye front ni tiempo real.

## Paquete `ar.utn.tup.goblinmaster.treasury`

| Clase | Qué hace |
|---|---|
| `Wallet` | Entidad de un monedero. No tiene setters de las monedas: el saldo solo cambia con `applyBalance`, que llama `MovementService` al registrar un movimiento, y que además sube `version`. |
| `WalletMovement`, `WalletMovementEntry` | Entidades `@Immutable`, sin setters. Un movimiento y sus asientos. |
| `TreasurySettings` | Configuración por campaña (`playersCanTransfer`). |
| `WalletRepository` | `lockAll` (`SELECT … FOR UPDATE` en orden de id), `findByCampaign`, `findInCampaign` e `insertMissingCharacterWallets` (`INSERT IGNORE … SELECT`, idempotente). |
| `WalletMovementRepository` | Extiende `Repository`, no `JpaRepository`: solo `save` y consultas. No tiene ningún método para editar ni borrar. |
| `TreasuryAccess` | Todas las reglas de visibilidad y permisos. |
| `WalletProvisioner` | Crea los monederos de personaje que falten, en su propia transacción y solo para miembros. |
| `TreasuryService` | Resumen, monederos, visibilidad, fondos compartidos y configuración. |
| `MovementService` | Ingresos, retiros, transferencias, cambios, ajustes, correcciones, vista previa e historial. |
| `TreasuryMapper` | Arma las respuestas aplicando la visibilidad. |
| `TreasuryErrors` | Traduce `MoneyException`: 409 si faltan fondos y 400 en el resto, con las monedas en el idioma pedido (`gp` en inglés). |
| `TreasuryController` | Endpoints bajo `/api/campaigns/{id}/treasury`. |

## Endpoints

| Método y ruta | Quién | Respuesta |
|---|---|---|
| `GET /` | Miembro | Resumen: monederos de personajes y fondos (sin saldo si no puede verlo), destinos de transferencia válidos para quien pide, total visible y configuración. Antes crea los monederos de personaje que falten. |
| `PATCH /settings {playersCanTransfer}` | Director | 200 |
| `GET /wallets/{id}` | Quien puede ver el saldo | 200; 404 si no |
| `PATCH /wallets/{id}/visibility {visibility}` | El jugador dueño del PJ o el director | 200 |
| `POST /wallets` | Director | 201: crea un fondo |
| `PATCH /wallets/{id}` | Director | 200: edita un fondo |
| `POST /wallets/{id}/archive` y `/restore` | Director | 200: archiva o restaura un fondo |
| `POST /movements` + `Idempotency-Key` | Según el tipo | 201; 200 si la clave se repite con el mismo pedido |
| `POST /movements/preview` | Según el tipo | 200, sin guardar |
| `POST /movements/{id}/correct` + `Idempotency-Key` | Director | 201 |
| `GET /movements?walletId&characterId&type&from&to&before&limit` | Miembro | Lo que puede ver |

## Permisos

| | Director | Jugador |
|---|---|---|
| Ver un saldo | Todos | El propio, los `PARTY` (salvo PNJ ocultos) y los fondos `PARTY` |
| Ver un historial | Todo | El de sus monederos y el de los fondos `PARTY` |
| Ingresar, retirar o cambiar monedas | En cualquier monedero | En los suyos |
| Transferir entre personajes | Sí | Desde uno suyo, si el director lo habilitó |
| Depositar en un fondo o retirar de él | Sí | Según los permisos de ese fondo, y siempre desde o hacia un monedero propio |
| Ajustes y correcciones | Sí | No |

Otras reglas:

- Lo que no puede ver responde 404, aunque sea de otra campaña.
- Los PNJ ocultos salen anónimos en el historial, sin id ni nombre.
- Con la campaña archivada todo es de solo lectura (409).
- Un monedero cuyo personaje se quitó de la campaña queda **congelado**: el director lo ve, nadie lo opera, y si el personaje vuelve recupera el mismo monedero.

## Integridad

- **Atomicidad.** Cada operación es una transacción. Si algo falla (fondos, tope o permisos), no cambia ningún saldo ni queda ningún movimiento. Los CHECK de V58 son la segunda red.
- **Concurrencia.** Los monederos se bloquean con `SELECT … FOR UPDATE` en orden de id, y esa es la primera lectura de esos monederos en la transacción. Así no se pierden actualizaciones y dos operaciones nunca se esperan en cruz.
- **Aislamiento `READ COMMITTED`.** Lo usan las operaciones que escriben. Se eligió durante la implementación: después del bloqueo, la búsqueda de la clave de idempotencia ve lo último confirmado sin tomar *gap locks*. En REPEATABLE READ, esa búsqueda tendría que haber sido una lectura con bloqueo, y una lectura con bloqueo sobre una clave inexistente toma un *gap lock*: dos operaciones del mismo usuario sobre monederos distintos podían terminar en un deadlock.
- **Idempotencia.** El header `Idempotency-Key` es obligatorio, con 8 a 64 caracteres. La clave es única por usuario. Se guarda el SHA-256 del pedido ya leído:
  - la misma clave con el mismo pedido devuelve el original (200);
  - con otro pedido, responde 409.
- **Conflictos de bloqueo.** `GlobalExceptionHandler` ahora responde 409 ("Otro cambio se hizo al mismo tiempo. Probá de nuevo") ante un `ConcurrencyFailureException` (espera agotada o deadlock), en vez de 500. Vale para todo el backend.
- **Inmutabilidad.** No hay endpoints para editar ni borrar movimientos. Las entidades son `@Immutable` y el repositorio no tiene métodos de escritura. Un error se corrige con un movimiento `CORRECTION` que apunta al original, una sola vez.
- **Baja de cuenta.** `AccountDeletionService` no cambió. Los movimientos quedan y el autor sale como `null`, porque la fila de `users` se anonimiza y no se borra.
- **CORS.** `Idempotency-Key` se sumó a los headers permitidos en `SecurityConfig`.

## Decisiones tomadas durante la implementación

- **El jugador no "deposita" en un fondo de la nada.** Aportar al fondo común es una transferencia desde su monedero, y solo si el fondo lo permite. Ingresar dinero sin origen en un fondo es cosa del director, para que el fondo no crezca con dinero inventado.
- **Transferir entre dos personajes propios no necesita el permiso de transferencias.** Ese permiso es para mandarle dinero a otro jugador.
- **El saldo de otro jugador en `PARTY` no incluye su historial**, solo el saldo. Así lo preveía el plan.
- **Para corregir hay que reactivar primero.** No se corrige un movimiento si alguno de sus monederos está congelado.

## Pruebas

Las matrices están en `docs/testing.md`, sección 2.7.2.

| Clase | Casos |
|---|---|
| `TreasuryIT` | TR-01..14 |
| `TreasuryPermissionIT` | TP-01..12 |
| `TreasuryConcurrencyIT` | TC-01..03 (16 hilos) |
| `AccountDeletionIT` | Un caso nuevo |

Resultados:

- `./mvnw verify` completo: **136 unitarios + 155 IT** (125 anteriores y 30 nuevos), sin fallos.
- Cobertura combinada: **90,3 % de líneas y 79,6 % de ramas**. Antes era 87,7 % y 75,7 %. El paquete `treasury` solo llega a 98,3 % de líneas y 88,8 % de ramas.
- En los logs de los IT no aparecen deadlocks, esperas agotadas ni errores 500.
- El backend de desarrollo arranca contra `goblinmaster` con `ddl-auto=validate`.
- Smoke test a través del proxy de Next, con cookie de sesión y CSRF:

  | Prueba | Resultado |
  |---|---|
  | Depósito de 175,5 PO | 175 PO y 5 PP |
  | La misma clave otra vez | 200, sin duplicar |
  | Vista previa y retiro de 5 PC | Quedan 4 PP y 5 PC |
  | Sin clave | 400 |
  | Sin token CSRF | 403 |

  La campaña de prueba (id 4 en `goblinmaster`) quedó archivada.
- Un error encontrado al correr: `request_hash` es `CHAR(64)` en V58 y la entidad lo mapeaba como `VARCHAR`. Se corrigió con `@JdbcTypeCode(SqlTypes.CHAR)`.

## Lo que sigue (Etapa C)

La interfaz: pestaña "Tesorería" en la campaña, vista de cada monedero, formularios con vista previa y el historial con filtros.
