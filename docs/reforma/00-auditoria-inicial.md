# Reforma "Goblin Master centrado en campañas": auditoría inicial

Fecha: 2026-12-08. Es el punto de partida de las cinco etapas de la reforma:

1. Navegación y dashboard.
2. Ventanas flotantes e independientes.
3. PJ y NPC genéricos.
4. Tiradas y tiradas secretas.
5. Integración y estabilización.

Se trabaja de a una etapa: cada una se implementa, se prueba y queda esperando la aprobación antes de pasar a la siguiente.

## 1. Frontend (`globinMasterFront`)

| Área | Estado antes de la reforma |
|---|---|
| Navegación (`src/components/layout/NavBar.tsx`) | Barra plana: Iniciativa, Conjuros, Dotes, Reglas, Campañas* y Reglas caseras* (* solo con sesión). Perfil y Admin van en el menú del usuario. El menú móvil (`#menu-movil`) antepone "Inicio". |
| Portada `/` | Página de servidor estática y orientada a Pathfinder: el hero "Tu mesa de Pathfinder, en orden.", un ejemplo de iniciativa y una grilla con los mismos destinos de la barra. **No había dashboard.** |
| Login | Sin `next`, redirigía a `/campanas`. |
| `/campanas` | Filtros Activas, Archivadas y Todas, más búsqueda por nombre. Tiene los modales "Nueva campaña" y "Unirme con código". |
| `/campanas/[id]` | Pestañas Personajes, Experiencia, Contenido casero y Jugadores, con la pestaña activa en estado local. Incluye editar, archivar o reactivar, el código de invitación, dejar la campaña, transferir, los miembros, los personajes, la XP y el contenido casero. |
| Gestor de iniciativa | Existe en `src/components/initiative/*` con `useIniciativaStore`. Vive solo en memoria, sin API ni persistencia. Desde la campaña se llega con "Preparar combate" (`EncounterModal`). |
| Gestor de tiradas | No existe. |
| Protección de rutas | `src/middleware.ts` exige la cookie `gm_session` en `/campanas`, `/perfil`, `/reglas-caseras` y `/admin`. Además, `ProtectedRoute` y `AdminGuard` protegen del lado del cliente. |
| Redirecciones | `legacyRoutes` en `next.config.ts` (rutas en inglés del front anterior). |

## 2. Backend (`GoblinMaster`)

| Área | Estado antes de la reforma |
|---|---|
| Roles por campaña | `CampaignMember.CampaignRole` = `OWNER` (el director) y `PLAYER`. `CampaignAccessService` no da acceso a las campañas por ser ADMIN global. |
| Campaña archivada | `active=false` + `deleted_at`. Es de solo lectura: los cambios responden 409. |
| Personajes | La entidad `Character` tiene `user_id` (nullable), `created_by`, `max_hp`, `base_initiative` e `is_npc`, que se deriva de si hay jugador asignado. Se relaciona con las campañas en N:M a través de `campaign_characters`, con borrado lógico. **No tiene** atributos, notas, imagen ni tipo explícito. |
| Iniciativa y tiradas | No hay entidades ni endpoints. |
| "Últimas campañas" | No había `last_opened`. `GET /api/campaigns` ordena por `created_at DESC`. |
| Sesión | JWT en la cookie `HttpOnly` `gm_session`, del mismo origen gracias al proxy de Next, con CSRF por doble envío y revocación por `token_version`. |

## 3. Qué implica para cada etapa

- **Etapa 1:** el modelo alcanzaba para reorganizar la navegación. La única necesidad real de base de datos era "últimas campañas usadas", y el usuario eligió guardarlas en el backend con la migración V53.
- **Etapa 2:**
  - La cookie de sesión es del mismo origen, así que en principio una ventana nueva del navegador comparte la sesión. **Hay que verificarlo** en esa etapa, junto con el CSRF y el cierre de la ventana principal.
  - Las rutas de las herramientas ya existen desde la Etapa 1: `/herramientas/iniciativa` y `/herramientas/tiradas`.
- **Etapa 3:**
  - Hay que **ampliar** `characters` en lugar de crear otra tabla.
  - Hay que decidir cómo convive la relación N:M actual con el `campaign_id` que propone el pedido.
- **Etapa 4:** todo es nuevo: un motor de fórmulas en el backend, tiradas, tiradas grupales y visibilidad.
