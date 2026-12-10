# Informe final de la auditoría

**Goblin Master**: API REST (`GoblinMaster/`, Spring Boot) y frontend (`globinMasterFront/`, Next.js). Las nueve fases se hicieron el 2026-12-05. Todos los números de este informe salen de corridas reales de la Fase 9, salvo que se indique otra cosa.

## 1. Resumen ejecutivo

**Lo técnico está terminado, pero el sitio no se puede publicar todavía.** Faltan decisiones y trámites que no se resuelven con código.

- **Seguridad:** se corrigieron los 3 hallazgos críticos y los 3 altos de la Fase 1. Lo único que queda es borrar la API key vieja de Cloudinary, que hace el usuario.
- **Pruebas:** 37 unitarios y 77 de integración en el backend (80,6 % de líneas), 77 unitarios en el front y 29 E2E con axe. Ninguna falla.
- **Rendimiento y accesibilidad:** Lighthouse da 100 en las cuatro categorías, en 4 páginas, en móvil y escritorio.
- **Producción:** las imágenes Docker, el compose con HTTPS, las copias de seguridad y la guía están listos y se probaron de punta a punta en local. No se desplegó.
- **Bloqueantes para publicar** (sección 14):
  - los datos del titular;
  - la revisión de un abogado;
  - la sección 15 de la OGL;
  - la inscripción en la AAIP;
  - las transferencias internacionales;
  - borrar la key vieja de Cloudinary.

## 2. Alcance y método

| Fase | Contenido | Documento |
|---|---|---|
| 1 | Informe inicial: código, dependencias, secretos, esquema | [`01-informe-inicial.md`](01-informe-inicial.md) |
| 2 | Plan de pruebas e infraestructura: Testcontainers, JaCoCo, Vitest, Playwright + axe | `docs/testing.md` de cada proyecto |
| 3 | Pruebas y registro de los fallos reales | idem, sección 3 |
| 4 | Correcciones críticas, altas y medias | `01-informe-inicial.md` §4 |
| 5 | Base de datos y seguridad: cabeceras, CSP, dependencias, amenazas | [`../seguridad.md`](../seguridad.md) |
| 6 | Rendimiento, accesibilidad y UX | [`rendimiento-accesibilidad.md`](../../../globinMasterFront/docs/rendimiento-accesibilidad.md) |
| 7 | Documentación legal (borradores) | [`../legal.md`](../legal.md) |
| 8 | Producción, sin desplegar | [`../despliegue.md`](../despliegue.md), [`../variables-entorno.md`](../variables-entorno.md) |
| 9 | Pruebas finales y este informe | este archivo |

**Restricciones que se respetaron en todas las fases:**
- no se modificó ninguna migración aplicada;
- no se usaron datos reales de usuarios;
- no se expusieron secretos;
- no hubo operaciones destructivas sobre la base de desarrollo;
- no se desplegó nada;
- no se inventaron datos del titular ni resultados.

Cada fase terminó con el OK del usuario.

## 3. Arquitectura final

```mermaid
flowchart LR
    U[Navegador] -- HTTPS --> C[Caddy]
    C --> W[Next.js standalone<br/>CSP con nonce, middleware]
    W -- /api y /auth<br/>misma red interna --> A[Spring Boot, perfil prod<br/>cookie HttpOnly + CSRF]
    A -- TLS --> D[(MySQL 8.0<br/>Flyway V1–V52)]
    A -.-> CL[Cloudinary]
```

- **Cookies de primera parte:** el navegador le habla solo al front. Next reenvía `/api` y `/auth` al backend, así que la sesión viaja en cookies del propio dominio.
- **Puertos y redes:** solo Caddy publica puertos. La base está en una red que solo ve el backend.

## 4. Hallazgos y su estado

Gravedad: C = crítico, A = alto, M = medio, B = bajo.

| Hallazgo | Grav. | Estado |
|---|:-:|---|
| S1 Next con vulnerabilidades (RCE) | C | ✅ Next 15.5.29, axios 1.22.0; `npm audit`: 0 |
| S2 Secretos en el historial de git | C | ✅ parcial: `JWT_SECRET` y la contraseña de la base rotados. ⏳ Falta borrar la API key vieja de Cloudinary (usuario). Limpiar el historial es opcional |
| S3 JWT en `localStorage`, sin CSP | C | ✅ Cookie `HttpOnly` + CSRF *double submit* + CSP con nonce y `strict-dynamic` |
| S4 / S5 Enumeración y exposición de emails | A / M | ✅ Miembros por `userCode`; el email solo se muestra al propio usuario |
| S6 / N2 Asignación de personajes | M | ✅ Solo a uno mismo o a miembros; si no, 404 |
| S7 Fuerza bruta | M | ✅ `AuthRateLimiter` (429 + `Retry-After`), probado detrás de Caddy |
| S8 El registro revela si el email existe | M | ⏳ Aceptado. Se cierra con verificación de email |
| S9 JWT sin revocación | M | ✅ `token_version` (V50) y `POST /auth/logout` |
| S10 Subidas validadas solo por `Content-Type` | M | ✅ *Magic bytes* |
| S11 Mensajes internos en los errores | M | ✅ Respuestas genéricas con log |
| S12–S14, S16 | B | ✅ 401 a anónimos, email en minúsculas, `@Size`, jjwt 0.13 |
| S15 MySQL sin SSL, puerto publicado | B | ✅ En producción: TLS obligatorio y sin puerto. En desarrollo se mantiene a propósito |
| N1 Campañas archivadas modificables | M | ✅ Solo lectura (409) |
| N3 / N4 Moderación de reglas; dejar la campaña y regenerar el código | B | ✅ |
| D1 Sin baja de cuenta | A | ✅ `DELETE /api/users/me`: anonimiza, transfiere o archiva las campañas, borra el homebrew y el avatar |
| D2 FK sin `ON DELETE` | M | ✅ Revisadas: las `NO ACTION` son a propósito |
| D3 N+1 | M | ✅ Medido con `QueryCountIT` |
| D4 Listas sin paginar | B | ✅ `limit` + `X-Total-Count` en conjuros |
| D5 `LIKE '%x%'` | B | ✅ Documentado: no hace falta con ~3750 filas |
| D6 `users.created_at` | B | ✅ V50 |
| T1 / T2 Sin tests en el front, pocos en el back | A | ✅ Sección 8 |
| F1 Protección de rutas solo en el cliente | M | ✅ `src/middleware.ts` |
| F2 Contraste | M | ✅ Colores corregidos; axe sin violaciones |
| F3 Product Identity de Paizo en la UI | M | ✅ Reemplazada |
| F4–F6 Código muerto, `<img>` sin optimizar, modal sin `inert` | B | ✅ |
| F7–F9 Idioma al iniciar sesión, etiqueta del avatar, menú móvil | M / A | ✅ |
| P1 Sin Dockerfile, perfil de producción, health ni copias | M | ✅ Fase 8 |
| P2 Sin cabeceras de seguridad | M | ✅ Fase 5 |
| P3 Primer ADMIN por SQL | B | Se mantiene, documentado |
| L1 Sin documentos legales | A | ✅ Borradores. ⛔ Faltan los datos del titular y el abogado |
| L2 Uso de contenido de Paizo | A | ✅ Aviso de la Community Use Policy textual. ⛔ Si se cobra, hace falta licencia comercial |

**Hallazgos de la Fase 9:**
- **El `Dockerfile` del front fallaba si no existe `public/`.** Git no guarda carpetas vacías, y la carpeta quedó vacía cuando se sacaron los archivos de la plantilla. Ahora el Dockerfile la crea antes de compilar.
- **Un backend viejo quedó corriendo** (Spring Boot 3.5.6, de una sesión anterior). No afectaba al código; se cerró.

## 5. Seguridad

Detalle en [`../seguridad.md`](../seguridad.md). Resumen de lo que hay hoy:

- **Sesión y revocación:**
  - cookie `gm_session` con `HttpOnly`, `SameSite=Lax` y `Secure` en producción;
  - CSRF con `XSRF-TOKEN` / `X-XSRF-TOKEN`;
  - revocación por `token_version`;
  - JWT HS256 con el algoritmo fijo.
- **Límite de intentos:** login por IP y por email, y registro por IP. Detrás de Caddy usa la IP real: se probó en la Fase 8 que una cabecera `X-Forwarded-For` falsa no lo saltea.
- **Cabeceras:**
  - front: CSP con nonce por petición, HSTS, `X-Frame-Options: DENY`, `nosniff`, `Referrer-Policy`, `Permissions-Policy` y COOP;
  - API: `default-src 'none'` y `no-store`.
- **Permisos por campaña** centralizados en `CampaignAccessService`. Hay pruebas de IDOR y una matriz de acceso por rol.
- **Superficie mínima en producción:** Actuator solo expone `health`, sin detalles y solo dentro de la red interna. Los errores no muestran mensajes internos.
- **Dependencias (Fase 9):**
  - `npm audit` da 0 vulnerabilidades;
  - el `pom` no cambió desde la revisión OSV de la Fase 5, salvo que se agregó Actuator, cuya versión la maneja Spring Boot 3.5.16. Esos 3 avisos de Spring Framework siguen sin aplicar.
- **Secretos (Fase 9):** el escaneo del árbol de trabajo no encontró ninguno; el único valor es el secreto de prueba de `application-test.properties`.

## 6. Privacidad y datos personales

- **Baja de cuenta:**
  - anonimiza email, nombre y biografía;
  - borra el avatar;
  - transfiere las campañas al jugador más antiguo o las archiva;
  - borra el homebrew;
  - cierra todas las sesiones.
- **Emails:** cada usuario ve solo el suyo, y el login responde con un mensaje genérico. Sigue pendiente S8.
- **Aceptación de los términos:** se guarda la versión y la fecha (V52).
- **Cookies:** solo las necesarias (`gm_session`, `gm_auth`, `XSRF-TOKEN`, `NEXT_LOCALE`), así que no hace falta banner.
- **Logs:** el backend no registra contraseñas, tokens ni cuerpos de peticiones. Caddy registra las IP, con un tope de tamaño.
- **Copias de seguridad:** contienen datos personales. Hay que guardarlas cifradas fuera del servidor, y el plazo de conservación va en la política de privacidad (hoy `[COMPLETAR]`).

## 7. Base de datos

- **Flyway V1–V52**, con el hueco V18–V19 documentado. Las migraciones que agregó el trabajo de 2026-12-05:
  - V45–V49: i18n;
  - V50: `token_version`, `created_at`, `deleted_at`;
  - V51: CHECK de iniciativa y de XP, `token_version` no negativo;
  - V52: aceptación de los términos.
- **Instalación limpia:** en cada `./mvnw verify`, Testcontainers aplica todas las migraciones sobre un MySQL 8.0 vacío y Hibernate valida el esquema (DB-01). En la Fase 8 se repitió con el compose de producción y el perfil `prod`.
- **Restricciones:** hay pruebas de las restricciones de V51 (DB-04) y de los borrados en cascada de traducciones y niveles (DB-03).

## 8. Pruebas y cobertura (corrida final, Fase 9)

| Suite | Comando | Resultado |
|---|---|---|
| Backend unitarios | `./mvnw verify` | ✅ 37, 0 fallos |
| Backend integración (Testcontainers) | idem | ✅ 77, 0 fallos (`BUILD SUCCESS`) |
| Cobertura JaCoCo combinada | idem | **80,6 % de líneas, 63,9 % de ramas** (solo unitarios 13,5 / 18,0; solo integración 78,5 / 54,6) |
| Front lint y tipos | `npm run lint`, `npm run typecheck` | ✅ Sin errores |
| Front unitarios (Vitest) | `npm run test:coverage` | ✅ 77 en 14 archivos, 0 fallos. Cobertura: 19,4 % de líneas y 14,9 % de ramas |
| Front build | `npm run build` | ✅ JS compartido 182 kB |
| E2E (Playwright + axe) | `npm run test:e2e` | ✅ 29 pasan, 1 omitido a propósito (E-09 solo corre en móvil), en 1,4 min |
| Imágenes Docker | `docker build` de las dos | ✅ api 586 MB (usuario `app`), web 361 MB (usuario `node`, con los 6 documentos legales; `/legal/terminos` responde 200) |
| Dependencias del front | `npm audit` | ✅ 0 vulnerabilidades |

**Por qué la cobertura del front es baja a propósito:** Vitest cubre la lógica compartida (validación, errores, stores, idioma, markdown legal, middleware) y los componentes base. Las páginas se prueban con los E2E, que Vitest no mide.

Las matrices de casos están en `GoblinMaster/docs/testing.md` y `globinMasterFront/docs/testing.md`.

## 9. Rendimiento y accesibilidad

**Lighthouse en la Fase 9:**
- **Puntajes:** 100 · 100 · 100 · 100 (rendimiento, accesibilidad, buenas prácticas, SEO) en las 8 mediciones: inicio, `/conjuros`, la ficha de un conjuro y `/campanas` con sesión, en móvil y en escritorio.
- **Cómo se midió:** sobre el build de producción, con el mismo procedimiento que en la Fase 6.

| Página | Antes (Fase 6) | Fase 9 | LCP móvil antes → ahora |
|---|:-:|:-:|:-:|
| Inicio | 100 · 96 · 100 · 90 | 100 · 100 · 100 · 100 | 0,9 s → 1,0 s |
| `/conjuros` | 99 · 100 · 100 · 90 | 100 · 100 · 100 · 100 | 0,9 s → 0,9 s |
| Ficha de conjuro | **84** · 100 · 100 · 90 | 100 · 100 · 100 · 100 | **4,0 s → 0,8 s** |
| `/campanas` | 93 · 98 · 100 · 90 | 100 · 100 · 100 · 100 | 1,1 s → 1,2 s |

La columna "Antes" son los puntajes en móvil. En móvil, el *Total Blocking Time* quedó entre 0 y 80 ms y el CLS en 0. En escritorio, el LCP está entre 0,2 y 0,3 s.

**axe:** WCAG 2.0, 2.1 y 2.2, niveles A y AA, en 16 vistas, sin violaciones (E-10). Hay pruebas de navegación con teclado (A11Y-01 a A11Y-04).

## 10. Internacionalización y contenido oficial

- **Idiomas de la interfaz:** español e inglés con next-intl, sin prefijo en las rutas. El idioma se elige por la cookie `NEXT_LOCALE`, después por `Accept-Language`, y si no hay ninguno, `es`.
- **Idiomas del contenido:** tablas `*_translations`, con `LocaleResolver` en el backend.
- **Contenido importado:** el contenido oficial de Foundry (PF1 en inglés, `pf1e-es` en español) se carga con `--import-official`. Son 1683 conjuros, 227 dotes y 151 reglas.
- **Importación en producción:** se corre como tarea aparte con `--exit-after-import`, en 21 s.
- **Cobertura del español:** solo se importa lo que tiene traducción, que es ~56 % de los conjuros y ~73 % de las dotes. Ampliarlo queda como futuro.

## 11. Legal y licencias

Detalle en [`../legal.md`](../legal.md).

- **Borradores:** seis documentos publicados en `/legal`:
  - términos;
  - privacidad;
  - cookies;
  - propiedad intelectual;
  - normas de la comunidad;
  - eliminación de la cuenta.

  Los datos que faltan figuran como `[COMPLETAR]` y las dudas para el abogado como `[!REVISAR]`. El registro exige aceptarlos.
- **Paizo:** el aviso de la Community Use Policy (versión 2024) está textual. La CUP admite donaciones, publicidad y patrocinios; cobrar el acceso exige una licencia comercial (L6).
- **Licencias de terceros:** relevadas, sin incompatibilidades. Falta elegir la licencia del código propio y generar un `THIRD-PARTY-NOTICES`.

## 12. Producción y operación

Detalle en [`../despliegue.md`](../despliegue.md) y [`../variables-entorno.md`](../variables-entorno.md).

- **Imágenes:**
  - backend: JRE 21, usuario sin privilegios;
  - front: standalone, usuario `node`.
- **Perfil `prod`:**
  - cookies `Secure`;
  - logs JSON (ECS);
  - cabeceras del proxy;
  - apagado ordenado;
  - sin valores por defecto inseguros.
- **`deploy/docker-compose.prod.yml`:**
  - Caddy con HTTPS automático;
  - MySQL con TLS obligatorio y en una red aparte;
  - chequeos de salud en la base, el backend y el front;
  - logs con tope de tamaño.
- **Copias:** `backup.sh` hace la copia, la comprueba y borra las viejas. `restore.sh` pide confirmación y hace una copia previa. Los dos se probaron.
- **Ya documentado:** actualización, rollback (con y sin migraciones), monitoreo externo y logs.
- **Límites conocidos:**
  - una sola instancia (el límite de intentos guarda los contadores en memoria);
  - un solo servidor, sin alta disponibilidad;
  - unos segundos sin servicio al actualizar.

## 13. Secretos

| Secreto | Estado |
|---|---|
| `JWT_SECRET` de desarrollo | ✅ Rotado el 2026-12-05 (era el que estuvo versionado) |
| Contraseña de la base de desarrollo | ✅ Rotada (`ALTER USER` en `gm_mysql`) |
| API key de Cloudinary | ⏳ **Bloqueante.** El usuario tiene que generar una nueva, ponerla en `.env` y **borrar la vieja** en la consola |
| Historial de git | Opcional una vez rotado todo. Los pasos para los dos repos están en el historial de la conversación (`git filter-repo --replace-text`) |
| Producción | Valores nuevos y distintos a los de desarrollo (`openssl rand`), en `deploy/.env.production` con permisos `600` |

La carpeta de respaldo `D:\Portfolio\GoblinMasterFinal_backup_2026-12-04` tiene los valores viejos: no la publiques y borrala cuando ya no haga falta.

## 14. Pendientes y checklist de publicación

### Bloqueantes (antes de abrir al público)
- [ ] Borrar la API key vieja de Cloudinary y usar una nueva (S2)
- [ ] L1: datos del titular en los seis documentos (nombre o razón social, CUIT, domicilio, email)
- [ ] L2: revisión de un abogado de los seis documentos
- [ ] L3: avisos de copyright de los 124 libros fuente en la sección 15 de la OGL
- [ ] L4: inscripción en el Registro Nacional de Bases de Datos (AAIP)
- [ ] L5: proveedor de alojamiento y transferencias internacionales
- [ ] L6: solo si se cobra el acceso, licencia comercial de Paizo y botones de arrepentimiento y de baja
- [ ] Servidor, dominio y DNS; `.env.production` con secretos nuevos; primer despliegue siguiendo `despliegue.md` §3
- [ ] Copias diarias con `cron` y una copia fuera del servidor, cifrada

### Importantes
- [ ] Monitoreo externo de disponibilidad (`/legal`) con aviso por email
- [ ] Límite general de peticiones por IP en el proxy (el plugin de *rate limit* de Caddy o un firewall del proveedor)
- [ ] Plazos de conservación de copias y logs en la política de privacidad
- [ ] Pedir de nuevo la aceptación cuando cambie la versión de los documentos
- [ ] Exportación de los datos del usuario (`GET /api/users/me/export`)
- [ ] Probar una restauración en un entorno aparte cada tanto

### Recomendados
- [ ] Verificación de email al registrarse (cierra S8)
- [ ] Licencia del código propio y `THIRD-PARTY-NOTICES` en las imágenes
- [ ] Borrar las campañas archivadas sin participantes tras una baja
- [ ] Traducir los documentos legales al inglés después de la revisión
- [ ] Limpiar el historial de git de los dos repos (opcional, ya rotado)

### Futuro
- [ ] Ampliar la importación: entradas sin traducción y dotes de `pf-content`
- [ ] Redis para el límite de intentos si hay más de una instancia
- [ ] Spring Boot 4 / Spring Framework 7 y quitar los *overrides* de versiones del `pom` y de `package.json`
- [ ] Actualizar Flyway si se migra a MySQL 8.4
