# Tesorería — Etapa D: tiempo real (SSE)

Fecha: 2026-12-10. Los saldos y el historial se actualizan solos cuando otro usuario opera, sin recargar la página.

## Cómo funciona

```mermaid
sequenceDiagram
    participant DM as Director
    participant API as Backend
    participant S as TreasuryStreamService
    participant J as Jugadora (EventSource)
    J->>API: GET /treasury/stream
    API-->>J: event: ready (retry 3000)
    DM->>API: POST /treasury/movements (robo oculto)
    API->>API: commit
    API->>S: TreasuryChanged (AFTER_COMMIT)
    S->>S: filtra por suscriptor (TreasuryEventFilter)
    S-->>J: event: movement {walletIds:[3], movementId:null}
    J->>API: GET /treasury y /movements (con permisos)
```

1. **Cada cambio publica un `TreasuryChanged`** dentro de su transacción. Lo publican:
   - movimientos y correcciones (`persist`);
   - revelar un robo;
   - la configuración;
   - crear, editar, archivar o cambiar la visibilidad de un monedero.
   - Fuera de la tesorería, también lo publican estos cambios, porque alteran qué monederos ve cada uno:
     - mostrar u ocultar un PNJ;
     - sumar o quitar un personaje de la campaña;
     - archivar o reactivar la campaña;
     - que un jugador deje la campaña o lo quiten.
2. **`TreasuryStreamService` lo reparte después del commit**, en un hilo aparte (`treasuryStreamExecutor`):
   - Una transacción que se deshace no avisa nada.
   - Una operación repetida con la misma `Idempotency-Key` tampoco avisa.
3. **El reparto se filtra por suscriptor.** `TreasuryEventFilter` vuelve a resolver la membresía y aplica las reglas de `TreasuryAccess`:
   - **Movimiento o revelación:** llegan solo los ids de los monederos cuyo saldo puede ver. Si no ve ninguno, no recibe nada. El id del movimiento llega si puede ver ese movimiento en el historial.
   - **Robo oculto (y su corrección):** el jugador recibe que cambió el saldo de su monedero, sin el id del movimiento y sin el monedero del ladrón si es un PNJ oculto.
   - **Monedero:** llega siempre, con los ids que la persona tiene en su lista (quizás ninguno). Así un fondo que pasa a privado desaparece de su pantalla.
   - **Configuración:** llega a todos.
   - **Si ya no es miembro**, la conexión se cierra.
4. **El evento solo trae ids** (`{walletIds, movementId}`), sin montos ni nombres. El cliente vuelve a pedir el resumen y el historial, que aplican todos los permisos.

## Backend

- **Paquete `treasury/stream`:**

  | Clase | Qué hace |
  |---|---|
  | `TreasuryChanged` | El evento |
  | `TreasuryEventPayload` | Los datos que recibe cada suscriptor |
  | `TreasuryEventFilter` | Decide qué recibe cada suscriptor |
  | `TreasuryStreamService` | Las conexiones y el reparto |
  | `TreasuryStreamController` | `GET /api/campaigns/{id}/treasury/stream` |
  | `TreasuryStreamConfig` | El executor y `@EnableScheduling` |

- **Eventos SSE:** `ready` (con `retry: 3000`), `movement`, `reveal`, `wallet` y `settings`. Cada 25 s se manda un comentario `:ping` para que los proxies no corten la conexión.
- **Límites:**

  | Propiedad | Valor por defecto | Para qué |
  |---|---|---|
  | `app.treasury.stream.timeout-ms` | 15 min | La conexión vence y el navegador reconecta. Al reconectar pasa otra vez por el filtro de JWT: una sesión revocada deja de recibir, como mucho, al vencer. |
  | `app.treasury.stream.max-per-user` | 5 | Por usuario. La sexta conexión cierra la más vieja. |
  | `app.treasury.stream.heartbeat-ms` | 25 s | El intervalo del latido. |

- **Cabeceras:** el stream responde `Cache-Control: no-cache, no-store, no-transform` y `X-Accel-Buffering: no`.
  - Sin `no-transform`, el proxy de Next comprime la respuesta con gzip y retiene los eventos: con curl no se veía, porque no pide gzip, pero el navegador no recibía nada.
  - Caddy (`encode`) también respeta `no-transform`.
- **Seguridad:** `SecurityConfig` permite el despacho `ASYNC`. Es el que usa Tomcat para cerrar el stream, y el pedido original ya pasó por la autorización. Sin esto, al vencer la conexión fallaría con la respuesta ya enviada.
- **Una sola instancia:** las conexiones viven en memoria. Con más de una instancia del backend haría falta un canal compartido (por ejemplo, Redis pub/sub).

## Front

- **`hooks/useTreasuryStream.ts`:** abre un `EventSource` y junta en una sola tanda los eventos que llegan con menos de 250 ms de diferencia. Devuelve el estado de la conexión:
  - `live`: conectado.
  - `connecting`: el navegador reconecta solo. Mientras tanto, consulta cada 30 s.
  - `polling`: el servidor rechazó la conexión (backend caído, sesión vencida, ya no es miembro). Consulta cada 30 s y reintenta conectar cada 30 s.
  - Al reconectar avisa un `resync`, por lo que pudo perderse en el medio.
- **`lib/treasury/stream.ts`:** los tipos, la lectura de los eventos y `affectsWallet`.
- **`TreasuryPanel`:** con cualquier evento, recarga el resumen y la primera página del historial.
- **`WalletView`:** recarga solo si el evento toca ese monedero (o es de configuración, de monederos o un `resync`).
- **`MovementHistory`:** tiene un nuevo `liveKey`. Recarga la primera página y une lo ya cargado con "Ver más", sin repetir movimientos. Si llegaron más de 20 movimientos de golpe, descarta lo viejo para no dejar un hueco. El ajuste se hace durante el render; con un efecto se veía un instante sin dos movimientos.
- **`LiveIndicator`:** "En vivo", "Conectando…" o "Se actualiza cada 30 s", con `role="status"`. Va en la tarjeta del total y en la vista del monedero.
- **Textos:** `treasury.live.*`, en es y en.
- No hay avisos emergentes cuando llega un evento: un robo oculto no debe notarse más que en el saldo.

## Pruebas

**Backend:** `TreasuryStreamIT` (TS-01..10).

| ID | Caso |
|---|---|
| TS-01 | Sin sesión, 401. Quien no es miembro, 403 o 404. El miembro recibe `ready` con `retry`, y las cabeceras `no-transform` y `X-Accel-Buffering`. |
| TS-02 | Un ingreso le llega al dueño y al director con el id. A otro jugador que no ve ese saldo no le llega. |
| TS-03 | Robo oculto: la jugadora recibe su monedero sin el id ni el PNJ; el director recibe todo. Al revelarlo, la jugadora recibe `reveal` con el id. |
| TS-04 | Un movimiento entre monederos que el jugador no ve no le llega. |
| TS-05 | Una operación rechazada o repetida (misma clave) no avisa. |
| TS-06 | Archivar un fondo y mostrar un PNJ avisan con `wallet`. |
| TS-07 | Quien deja la campaña pierde la conexión y no recibe más. |
| TS-08 | Con 7 conexiones del mismo usuario quedan 5; las más viejas se cierran. |
| TS-09 | La corrección de un robo oculto tampoco manda el id. |
| TS-10 | Un fondo del grupo avisa a todos con el id. |

**Front:** TF-30..36.

| ID | Caso |
|---|---|
| TF-30 | Lectura de los eventos y `affectsWallet`. |
| TF-31 | El hook se conecta a la URL de la campaña y junta los eventos en una tanda. |
| TF-32 | Al reconectar pide todo de nuevo (`resync`). |
| TF-33 | Si el servidor rechaza la conexión, consulta y reintenta cada 30 s; cuando conecta, deja de consultar. |
| TF-34 | Al desmontar cierra la conexión y no avisa más. |
| TF-35 | Sin `EventSource` en el navegador, consulta cada 30 s. |
| TF-36 | El historial recarga sin perder lo cargado con "Ver más". |

**Resultados:**

- Backend: `./mvnw verify`, **136 unitarios + 176 IT** sin fallos. Cobertura combinada: 90,7 % de líneas y 80,4 % de ramas; `treasury`, 98,1 % y 89,7 %; `treasury/stream`, 95,4 % y 88,0 %.
- Front: lint, `typecheck`, **159 tests** de Vitest y build, sin errores.

**Prueba manual** (campaña "Mesa de tesorería", con el director y la jugadora a la vez, a través del proxy de Next):

1. El director registra un ingreso de 4 PO a Brena. La jugadora lo ve en su historial en ~0,8 s, sin recargar, y su saldo pasa de 172 a 176 PO.
2. El director roba 1 PO en secreto. El saldo de la jugadora baja a 175 PO y el movimiento no aparece.
3. Con el backend caído, el indicador pasa a "Se actualiza cada 30 s". Al volver el backend, vuelve solo a "En vivo".
4. Con una instancia de prueba y la conexión vencida a los 4 s: se cierra limpia, sin errores de seguridad en el log.
5. axe sobre la pestaña y la vista del monedero a 390 px: sin violaciones. Consola: sin errores.

Una prueba de TT06 contaba todas las filas de `wallet_movement_reveals`. Ahora TS-03 también revela un robo en la misma base, así que el conteo se acotó a los movimientos del test.

## Para la Etapa E

- Probar el stream en el compose de producción, detrás de Caddy (`encode` y `reverse_proxy`).
- Hacer el E2E `e2e/tesoreria.spec.ts` con dos sesiones: una operación del director aparece sola en la pantalla de la jugadora.
