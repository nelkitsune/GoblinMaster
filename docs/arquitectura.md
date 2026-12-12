# Arquitectura de las funciones de campaña

Este documento explica cómo están hechas las funciones de mesa de Goblin Master: las ventanas de herramientas, las fichas de personaje, las tiradas y la tesorería. Los endpoints están en el [README](../README.md); las pruebas, en [`testing.md`](testing.md) y en `globinMasterFront/docs/testing.md`; la seguridad general, en [`seguridad.md`](seguridad.md).

**Regla común:** todos los permisos los valida el backend. Los controles de la interfaz son solo de presentación. Lo que un usuario no puede ver se filtra **en la consulta**, así que nunca llega en el JSON.

## 1. Herramientas en ventanas

Cada herramienta (gestor de iniciativa y gestor de tiradas) se abre de tres formas: en su página, en una **ventana flotante** dentro de la app o en una **ventana independiente** del navegador.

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

### 1.1 Ventanas flotantes

- **`useWorkspaceStore`** guarda las ventanas abiertas (`{ id, tool, campaignId, x, y, w, h, minimized, z }`) en `localStorage`. La disposición es del dispositivo, no del perfil: una posición pensada para un monitor grande no sirve en una notebook.
- Hay una ventana por herramienta y contexto (`initiative:local`, `initiative:12`). Abrir una que ya existe la restaura y la pasa adelante.
- **`FloatingWindow`** es un `section role="dialog" aria-modal="false"`. Se arrastra y redimensiona con Pointer Events, sin dependencias nuevas. Con teclado, las flechas la mueven y Mayús + flechas cambian el tamaño. Minimizada queda montada, así no pierde su estado. En el celular ocupa toda la pantalla.
- **`WorkspaceLayer`** va en el `AppShell`, así las ventanas siguen abiertas al navegar. Su capa (`z-[25]`) queda debajo del header y sus menús, de los modales y de los avisos.
- **Para sumar una herramienta:** su `ToolId` en `routes.ts`, sus páginas y una entrada en `components/workspace/tools.tsx`. El núcleo no cambia.

### 1.2 Ventanas independientes

- Rutas `/ventana/iniciativa` y `/ventana/tiradas`, sin barra ni pie, con `robots: noindex`.
- `openToolWindow` llama a `window.open` dentro del manejador del clic (si no, el navegador la bloquea) y con un nombre fijo, para reutilizar la misma ventana.
- **La sesión se comparte sola:** la cookie `HttpOnly` es del mismo origen. En la URL solo va `?campana=<id>`, nunca el token.
- `?campana=` es solo contexto y no da permisos: el middleware exige la cookie, la ventana verifica el rol y el backend valida cada pedido.
- Si se cierra la ventana principal, la independiente sigue funcionando: tiene su propia sesión y su estado vive en su `sessionStorage` o en el backend.

### 1.3 Sincronización

Se eligió **`BroadcastChannel`**: no pasa por la red y está en todos los navegadores actuales. Si no existe, cada ventana funciona por su cuenta.

| Canal | Mensajes | Uso |
|---|---|---|
| `gm:iniciativa` | `state`, `hello`, `version`, `reset` | El combate, con clave `local` o `c:<id>` |
| `gm:tiradas` | Tirada nueva | El historial de tiradas entre las ventanas del usuario |
| `gm:sesion` | Login, logout, idioma | Sin datos de la sesión. Un logout cierra la sesión local, borra los combates y cierra las ventanas de campañas en todas las demás |

- **Combate sin campaña:** local, en `sessionStorage`. Sobrevive a una recarga y no va al backend.
- **Combate de campaña:** la fuente de verdad es el backend, que guarda solo el último de cada campaña (`GET/PUT/DELETE /api/campaigns/{id}/encounter`, solo el director). Cada cambio se guarda después de 600 ms sin cambios nuevos, con la `version` cargada. Si responde **409** (otro dispositivo lo cambió), se recarga y se reparte a las demás ventanas. El `PUT` lee con `SELECT … FOR UPDATE`.
- **Cambio de usuario en el mismo navegador:** el navegador recuerda el id del último usuario (`gm:sesion:usuario`, sin token ni email). Si entra otra persona, se cierran las ventanas de campaña y se borran el combate y las tiradas locales del anterior.

## 2. Personajes: ficha, atributos y notas

Un personaje puede estar en varias campañas (`campaign_characters`, N:M). Por eso **la ficha se guarda en el personaje** (raza, clase, nivel, descripción, imagen) y **todo lo que depende de la mesa se guarda por campaña** (quién lo ve, los secretos del director, las notas).

| Tabla | Contenido |
|---|---|
| `characters` | La ficha, válida en todas sus campañas |
| `campaign_characters` | El vínculo, con `visible_to_players` (los PNJ entran ocultos) |
| `character_attributes` | Atributos `TEXT`, `NUMBER` o `BOOLEAN`. `campaign_id` NULL = del personaje. Un CHECK exige que los `dm_only` tengan campaña: **el secreto de un director nunca viaja a la campaña de otro** |
| `character_notes` | Notas por campaña y personaje, con autor y visibilidad |

### 2.1 Permisos

Todos se resuelven en `CharacterSheetService`, a partir de quién mira, desde qué campaña y con qué rol.

| Acción | Quién |
|---|---|
| Ver el personaje | El director siempre. Los jugadores ven los PJ y los PNJ visibles; **un PNJ oculto responde 404**, así no se revela que existe |
| Editar la ficha y los atributos públicos | Quien lo creó, su jugador o el director de una campaña **activa** donde está |
| Reasignar el PJ o volverlo PNJ | Quien lo creó o el director, no su jugador |
| Sumar, mostrar u ocultar un PNJ | Solo el director |
| Atributos secretos | Solo el director de esa campaña. A un jugador ni siquiera le llegan en el JSON |
| Dar de baja el personaje | Su creador o su jugador. El director lo quita de su campaña |
| Campaña archivada | Todo se lee y nada se escribe (409) |

### 2.2 Visibilidad de las notas

| `visibility` | La escribe | La leen |
|---|---|---|
| `DM_PRIVATE` | el director | solo el director |
| `SHARED` | cualquiera | toda la mesa |
| `PERSONAL` | un jugador | solo su autor (el director tampoco) |
| `PLAYERS` | un jugador | los jugadores, sin el director |
| `PLAYER_DM` | cualquiera | el autor, el director y el jugador del personaje |

Las acciones sobre una nota invisible responden 404, no 403, para no confirmar que existe. Al dar de baja una cuenta, sus notas `PERSONAL` se borran y las demás quedan sin autor.

## 3. Tiradas

Todas las tiradas las calcula el backend, también sin sesión (`POST /api/dice/roll`, público y con límite por IP). En una campaña, los jugadores tiran públicas y el director también secretas y grupales.

### 3.1 Motor (`dice/engine`, Java puro)

- **Parser descendente recursivo escrito a mano.** No usa `eval`, `ScriptEngine` ni expresiones regulares que ejecuten la entrada.

  ```
  expr := term (('+' | '-') term)*        (el primero puede llevar signo)
  term := INT
        | [INT] ('d' | 'D') (INT | '%') [('kh' | 'kl') INT]
  ```

- **Topes:** 100 caracteres, 20 términos, 1 a 100 dados por término y 200 en total, 2 a 1000 caras, constantes hasta 10 000 y hasta 10 modificadores con nombre por lista.
- **`DiceRoller`** recibe un `RandomGenerator`: en producción, `SecureRandom`; en los tests, uno con semilla. Devuelve el total, la expresión y el desglose (cada dado, cuáles se conservan y los modificadores).

### 3.2 Modelo

Una tirada grupal es **una operación con varios resultados**: `dice_rolls` (la operación, con `visibility` `PERSONAL`, `PUBLIC` o `SECRET`) y `dice_roll_results` (uno por objetivo, con una copia del nombre y el desglose en JSON). Así el historial pagina por operación sin partir un grupo, y conserva quién tiró aunque el personaje cambie de nombre o se borre.

### 3.3 Reglas de privacidad

- **Secretas:** para un jugador, la consulta solo incluye `PUBLIC`. Ni la fórmula, ni el total, ni la etiqueta de una secreta se leen de la base. Por id responde 404.
- **PNJ ocultos:** su resultado le llega a un jugador sin nombre ni id (`hiddenCharacter: true`).
- **Atributos "solo para el director":** en una grupal solo se usan si la tirada es secreta. En una pública el objetivo queda con `attributeMissing`, para que el total no revele el valor.
- **Jugadores:** solo con un PJ propio o sin personaje. Con el de otro o con un PNJ, 403.
- **Historial:** sin sesión queda en `sessionStorage` (últimas 50); con sesión, en la cuenta. El de una campaña se refresca cada 10 s.

## 4. Tesorería

Cada campaña tiene monederos (uno por personaje) y fondos compartidos (el fondo del grupo, un cofre, una deuda). Las operaciones son ingreso, gasto, transferencia, cambio de monedas, ajuste del director y robo del director.

### 4.1 Dinero

- **Monedas físicas por denominación:** 15 PO siguen siendo 15 PO; nunca se normaliza hacia arriba. Los decimales bajan a las monedas menores (175,5 PO = 175 PO y 5 PP), y un pago sin el cambio justo se hace con vuelto.
- **Sin `float` ni `double`:** montos en `BIGINT`, texto leído con `BigDecimal`. La lógica (`treasury/money`: `Coins`, `CoinAmountParser`, `PaymentCalculator`, `CoinExchange`) es Java puro.
- **El front no calcula vueltos ni cambios.** "Confirmar" se habilita solo con la vista previa del servidor al día. El equivalente en oro se muestra con `BigInt`, porque el total en cobre puede pasar el entero seguro de JavaScript.

### 4.2 Modelo

| Tabla | Contenido |
|---|---|
| `wallets` | El saldo por denominación. De personaje (colgado de `campaign_characters`) o de entidad |
| `wallet_movements` | La cabecera de cada operación, inmutable, con la clave de idempotencia |
| `wallet_movement_entries` | Un asiento por monedero afectado |
| `wallet_movement_reveals` | Cuándo y quién reveló un robo oculto |
| `treasury_settings` | La configuración de la campaña (por ejemplo, si se permiten transferencias entre jugadores) |

La base controla con CHECK que los saldos no sean negativos, que los montos cuadren y que cada tipo de movimiento tenga su forma.

### 4.3 Garantías

| Garantía | Cómo |
|---|---|
| El dinero no se crea ni se pierde | La suma de los asientos de cada monedero es su saldo; los tests de integración lo comprueban después de cada operación |
| Sin carreras | Cada operación bloquea sus monederos con `SELECT … FOR UPDATE`, en orden de id, en `READ_COMMITTED` (evita los *gap locks* de la búsqueda de idempotencia). Probado con 200 retiros a la vez, 100 transferencias cruzadas y la misma clave 10 veces |
| Sin duplicados | Header `Idempotency-Key` obligatorio, único por usuario y guardado con el hash del pedido. Repetido con el mismo pedido da 200; con otro pedido, 409 |
| Historial inmutable | Entidades `@Immutable` y repositorios sin métodos de edición ni borrado. Un error se deshace con una corrección; revelar un robo agrega una fila |
| Cada uno ve lo suyo | `TreasuryAccess` concentra las reglas de visibilidad y permisos |

### 4.4 Robos del director

El director puede robar desde el monedero de un personaje, con una tirada de Percepción opcional (escribe la CD y el resultado). Si el jugador no se da cuenta, el movimiento queda **oculto** para los jugadores hasta que el director lo revela: el jugador ve bajar su saldo, pero no el movimiento ni el destino. Si se da cuenta, el director concreta o frustra el robo, y frustrar no registra nada.

### 4.5 Tiempo real (SSE)

- `GET /api/campaigns/{id}/treasury/stream`. Los servicios publican un evento y `TreasuryStreamService` lo reparte **después del commit**, filtrado por suscriptor con las mismas reglas de `TreasuryAccess`.
- **El evento solo trae ids;** el cliente vuelve a pedir los datos con sus permisos. Un robo oculto solo le avisa al jugador el cambio de saldo, sin el id del movimiento.
- **`Cache-Control: no-transform` es obligatorio:** sin eso, el proxy de Next comprime el stream con gzip y el navegador no recibe nada.
- En el front, `useTreasuryStream` agrupa los eventos, resincroniza al reconectar y consulta cada 30 s si no hay conexión.
- Las conexiones viven en memoria: con más de una instancia del backend haría falta un canal compartido (por ejemplo, Redis pub/sub).

## 5. Matriz de permisos

`PermissionMatrixIT` comprueba los requisitos de punta a punta, y los E2E repiten los principales desde la interfaz.

| Requisito | Pruebas |
|---|---|
| Un jugador no lee las notas privadas del director | PM-01 (JSON crudo), CS-04, RF3-02, RF5-01 |
| Un jugador no lee tiradas secretas | PM-02, DR-05, RF4-02 |
| Un jugador no modifica personajes ajenos | PM-03, CS-05..08 |
| Un ajeno no accede a datos de la campaña | PM-04 (33 endpoints), RF5-02 |
| Un director no accede a campañas que no dirige | PM-05, PM-06 (un ADMIN tampoco) |
| Los parámetros de la URL no dan acceso | PM-07 (ids de otra campaña o inventados) |
| El código de invitación no le llega al jugador | PM-08 |
| Un robo oculto no se filtra | TT-01, TS-03, TS-09, TE-03 |

**Los administradores no tienen acceso a las campañas.** Un ADMIN es un usuario más en las campañas de las que no es miembro; su rol sirve para el contenido oficial.

## 6. Límites conocidos

- **Tiradas y notas sin tiempo real entre usuarios:** las tiradas de campaña se refrescan cada 10 s y las notas al recargar. Solo la tesorería usa SSE.
- **Combate de campaña:** si dos dispositivos lo editan a la vez, gana el primero que guarda y el otro recarga (409). No hay fusión de cambios.
- **Límite de tiradas por IP:** una mesa entera detrás de la misma IP lo comparte.
- **SSE con varias instancias:** necesita un canal compartido.
