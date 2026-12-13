# Seguridad de Goblin Master

Informe de la Fase 5 de la auditoría (2026-12-05). Reúne:
- la revisión de la base de datos;
- las cabeceras de seguridad;
- el análisis de dependencias;
- la matriz de amenazas con las defensas que tiene hoy la aplicación.

Las pruebas que verifican cada defensa están en [`testing.md`](testing.md) y en `globinMasterFront/docs/testing.md`.

Todo lo que se informa acá se ejecutó. Cuando algo no se pudo verificar, se dice.

## 1. Arquitectura de seguridad, en resumen

```
Navegador ──https──▶ Next.js (front, mismo origen) ──/api, /auth──▶ Spring Boot (API) ──▶ MySQL
            cookies: gm_session (HttpOnly), gm_auth, XSRF-TOKEN, NEXT_LOCALE      │ /internal (token)
Navegador ──https──▶ /media/* ─────────────────────────────────────▶ image-service ◀┘
```

- **Mismo origen:** el navegador solo le habla a Next. Next reenvía `/api/*` y `/auth/*` al backend (`rewrites` hacia `BACKEND_URL`), así que las cookies son de primera parte.
- **Sesión:**
  - el JWT (HS256) viaja en la cookie `gm_session`, con `HttpOnly`, `SameSite=Lax` y `Secure` en producción;
  - lleva un claim `tv` con la versión de sesión del usuario (`users.token_version`). El logout y la baja la incrementan, así que los tokens anteriores dejan de valer aunque no hayan vencido.
- **CSRF:** *double submit*. Una escritura que trae la cookie de sesión exige el header `X-XSRF-TOKEN`, igual a la cookie `XSRF-TOKEN`. Las peticiones con `Authorization: Bearer` (Postman, tests) no lo necesitan, porque ahí no hay cookie que el navegador mande sola.
- **Permisos:**
  - Spring Security separa lo público de lo autenticado;
  - los servicios validan dueño, miembro o ADMIN (`CampaignAccessService` y los `requireEditable` del contenido casero);
  - el rol se lee siempre de la base, nunca del token.
- **Imágenes:** las procesa y entrega un servicio propio (`image-service`). Spring es el único que le escribe, por `/internal/*` con un token Bearer (comparación en tiempo constante); el navegador solo llega a `/media/*`. Ver la sección 4.1.

## 2. Base de datos

### 2.1 Claves foráneas y borrados

Se revisaron las 31 FK del esquema (`information_schema`, base `goblinmaster` en V51). La reforma (V53–V57) las llevó a **44**; el estado actualizado está en la sección 2.1.1.

| Grupo | Regla actual | Evaluación |
|---|---|---|
| Traducciones, niveles de conjuro, prerrequisitos de una dote, contenido casero habilitado en campañas (lado del contenido) | `ON DELETE CASCADE` (V40) | Correcto: borrar el contenido borra lo que depende de él |
| Tablas de unión del lado de la campaña (`campaign_members`, `campaign_characters`, `campaign_feats`, `campaign_spells`) | `NO ACTION` | **Se mantiene.** Las campañas nunca se borran físicamente: se archivan. Un borrado accidental por SQL falla en lugar de llevarse los datos en cascada |
| FK hacia `users` (dueños de campañas, contenido, personajes, autor del XP) | `NO ACTION` / `RESTRICT` | **Se mantiene.** La baja de cuenta anonimiza al usuario y no lo borra (ver `AccountDeletionService`), así que estas FK nunca se disparan |
| `prereq_conditions.feat_id` (una dote como prerrequisito de otra) | `NO ACTION` | **Se mantiene a propósito.** Borrar una dote que es prerrequisito de otra responde 409 (`error.feat.isPrerequisite`) en lugar de dejar el prerrequisito vacío |
| `session_xp_log_participant.user_id` | `SET NULL` | Correcto: el registro histórico conserva el `display_name` |

**Conclusión:** no hace falta cambiar ninguna regla de borrado. El hallazgo D2 del informe queda cerrado sin migración.

#### 2.1.1 Actualización de la reforma (Etapa 5, V57)

Con V57 aplicada hay 44 FK: 21 `NO ACTION`, 16 `CASCADE`, 6 `SET NULL` y 1 `RESTRICT`.

| Tablas nuevas (V53–V56) | Regla | Por qué |
|---|---|---|
| `campaign_encounters.campaign_id`, `character_attributes.campaign_id`, `character_notes.campaign_id`, `dice_rolls.campaign_id` | `NO ACTION` | Lado de la campaña: las campañas se archivan. V55 y V56 las habían creado en `CASCADE`; **V57** las alinea sin tocar datos |
| `character_attributes.character_id`, `character_notes.character_id` | `CASCADE` | La baja de un personaje es lógica (`deleted_at`); el `CASCADE` solo actúa si alguien lo borra por SQL, y entonces sus atributos y notas no tienen sentido solos |
| `campaign_encounter_combatants.encounter_id`, `dice_roll_results.roll_id` | `CASCADE` | Son partes del combate y de la tirada |
| `campaign_encounter_combatants.character_id`, `dice_roll_results.character_id` | `SET NULL` | El combatiente y el resultado conservan el nombre; se pierde solo el vínculo |
| Autores (`character_notes.author_user_id`, `dice_rolls.created_by_user_id`, `campaign_encounters.updated_by_user_id`) | `SET NULL` | Como en la baja de cuenta: el contenido queda sin autor |

**Pendiente, no cambiado:** `campaign_rules.campaign_id` (V25) y `session_xp_log.campaign_id` (V26) siguen en `CASCADE` del lado de la campaña. Son anteriores a la reforma y quedaron fuera de V57; alinearlas pide una migración más.

### 2.2 Restricciones (V51)

V44 y las anteriores ya tenían restricciones para:
- OWNER único por campaña (`uq_cm_single_owner`);
- `user_code`, email y username únicos;
- nivel de conjuro de 0 a 9;
- PG máximos no negativos;
- XP de sesión no negativa;
- el idioma de las traducciones y del usuario;
- el tipo de dote y el tipo de prerrequisito.

V51 suma las que faltaban para repetir en la base lo que ya validan los DTO:

| Restricción | Regla | Por qué |
|---|---|---|
| `chk_characters_initiative` | `base_initiative BETWEEN -100 AND 100` | Mismo rango que `CharacterCreateRequest` |
| `chk_xplog_xp_max` | `xp_gained <= 10000000` | Mismo tope que `CreateSessionXpLogRequest` |
| `chk_users_token_version` | `token_version >= 0` | La versión de sesión solo crece |

La migración solo agrega restricciones; no toca filas. Antes de aplicarla se verificó que los datos de la base de desarrollo las cumplen. Se aplicó en `goblinmaster` y en `gm_test` sin errores, y Testcontainers la aplica en cada corrida sobre una base vacía (DB-01).

MySQL informa la violación con el error 3819, que Spring no clasifica como violación de integridad: llega como `UncategorizedSQLException`. Como los DTO validan antes, desde la API no se llega a ese punto; si pasara, el handler responde un 500 genérico.

### 2.3 Índices y búsquedas

- Todas las FK tienen índice. Las búsquedas por nombre usan `(locale, name)` en las tablas de traducción (V45–V49).
- La búsqueda con `LIKE '%texto%'` no puede usar índices. Con ~1700 conjuros, ~230 dotes y ~150 reglas (~3750 filas de traducción), un recorrido completo tarda milisegundos. **No se optimiza antes de tiempo** (D5): si el contenido creciera un orden de magnitud, la opción es un índice `FULLTEXT` con `ngram`.

### 2.4 Datos personales en la base

- **Se guarda:** email, username, hash BCrypt de la contraseña, rol, `user_code`, biografía, avatar (por FK a `images`; los archivos están en el servicio de imágenes), idioma, `created_at` y, si hubo baja, `deleted_at`.
- **No se guarda:** IPs, user agents ni ningún otro rastreo. El límite de intentos guarda IPs y emails **solo en memoria**, por un máximo de una hora, y nunca los escribe en la base ni en los logs.
- **Baja:** el usuario queda anonimizado (`deleted-<id>@invalid`) y su avatar propio se borra del servicio de imágenes. Las URL de Cloudinary de antes de la migración solo quedan en `image_migrations`, como registro para borrar esos archivos de la cuenta vieja.
- **Imágenes:** el servicio descarta todos los metadatos al procesar (EXIF, GPS, XMP, ICC): una foto con ubicación no la publica. El nombre del archivo es un UUID, nunca el nombre original.

## 3. Cabeceras de seguridad

### 3.1 Frontend (Next.js)

La CSP lleva un nonce distinto en cada petición y la arma `src/middleware.ts` (`src/lib/csp.ts`). Todas las páginas ya eran dinámicas, porque el layout lee la cookie de idioma, así que el nonce no le suma costo al render.

```
default-src 'self';
script-src 'self' 'nonce-<aleatorio>' 'strict-dynamic';
style-src 'self' 'unsafe-inline';
img-src 'self' data: blob:;
font-src 'self';
connect-src 'self';
object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'none'
```

- **Scripts:** solo corren los que llevan el nonce, sin `unsafe-inline` ni `unsafe-eval`. Next le pone el nonce a sus propios scripts; `'strict-dynamic'` deja que esos scripts carguen los chunks.
- **Estilos:** `unsafe-inline` hace falta por los atributos `style` de React y de `next/font`. Un estilo inyectado no puede ejecutar código; el riesgo que queda es solo visual.
- **Desarrollo:** se suman `'unsafe-eval'` (React reconstruye las pilas de llamadas con eval) y `ws:` (recarga en caliente).
- **Sin `upgrade-insecure-requests`:** rompería el build de producción servido por http en los E2E. En producción, el paso a https lo resuelven HSTS y el proxy (Fase 8).

**Cabeceras fijas** (`next.config.ts`):
- `Strict-Transport-Security: max-age=31536000; includeSubDomains`. Solo tiene efecto por https.
- `X-Content-Type-Options: nosniff`.
- `X-Frame-Options: DENY`.
- `Referrer-Policy: strict-origin-when-cross-origin`.
- `Permissions-Policy: camera=(), microphone=(), geolocation=(), payment=(), usb=()`.
- `Cross-Origin-Opener-Policy: same-origin`.
- Además, `poweredByHeader: false` saca `X-Powered-By`.

### 3.2 Backend (Spring Security)

La API devuelve JSON, nunca HTML, así que su CSP no permite cargar nada:
- `Content-Security-Policy: default-src 'none'; frame-ancestors 'none'`;
- `Referrer-Policy: no-referrer`;
- `Permissions-Policy`, igual que en el front;
- `Strict-Transport-Security: max-age=31536000 ; includeSubDomains`, solo en respuestas por https;
- de Spring, por defecto: `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY` y `Cache-Control: no-cache, no-store, max-age=0, must-revalidate`.

Las respuestas de la API que pasan por el proxy de Next conservan estas cabeceras. Se verificó con `curl` sobre `http://localhost:3000/api/rules`.

### 3.3 CORS: no es solo para desarrollo

El plan proponía dejar CORS solo para desarrollo. **La prueba mostró que no se puede:**
- el proxy de Next le reenvía al backend la cabecera `Origin` del navegador, pero el `Host` pasa a ser el del backend;
- Spring ve entonces cada escritura como una petición de otro origen;
- si `CORS_ALLOWED_ORIGINS` quedara vacía, todas las escrituras recibirían 403.

**Regla:** `CORS_ALLOWED_ORIGINS` tiene que contener el origen público del front (por ejemplo `https://goblinmaster.example`) y nada más. Así funciona además como un segundo control contra CSRF: una escritura con un `Origin` ajeno recibe 403 antes de llegar al controlador (SH-05).

## 4. XSS y archivos subidos

- No hay `dangerouslySetInnerHTML`, `innerHTML`, `eval` ni `new Function` en el front (búsqueda en `src/`).
- Todo el contenido, incluido el homebrew, se muestra como texto: React lo escapa.
- Las únicas URLs que vienen del backend son `imageUrl` y `avatarUrl`. Las arma **solo el servidor** (`ImageUrls`: siempre `/media/...` propio); ningún DTO de entrada las acepta.
- Los `href` dinámicos se arman con rutas internas e ids numéricos.
- Si apareciera un XSS igual:
  - la CSP le impide cargar o ejecutar scripts sin nonce;
  - la cookie de sesión es `HttpOnly`, así que no se puede leer;
  - `connect-src 'self'` impide mandar datos a otro dominio con `fetch`.

## 5. Dependencias

### 5.1 Frontend (`npm audit`)

| Momento | Resultado |
|---|---|
| Antes de la Fase 5 | 8 vulnerabilidades: 1 alta (`postcss` < 8.5.23, incluido dentro de `next`) y 7 moderadas (`minimatch` en las herramientas de lint) |
| Después | **0 vulnerabilidades** |

- **`minimatch`:** se corrigió con `npm audit fix`.
- **`postcss`:** npm solo proponía subir a Next 16, una versión mayor. En su lugar se fuerza `postcss@^8.5.34` dentro de `next` con `overrides` en `package.json`. Next 15.5.29 es la última de la rama 15.
- **Verificación:** lint, typecheck, Vitest, build y los E2E pasan con el cambio.
- **Al actualizar Next:** revisar si el override sigue haciendo falta y sacarlo.
- **Alcance real:** el `postcss` de Next solo procesa el CSS propio al compilar, nunca CSS de un usuario, así que el riesgo era bajo igual.

### 5.2 Backend (OSV.dev)

**No se corrió OWASP dependency-check.** Necesita descargar la base NVD completa, lo que sin una API key de NVD tarda mucho y se corta por el límite de pedidos.

En su lugar se consultó la API pública de [OSV.dev](https://osv.dev), que reúne los avisos de GitHub (GHSA), NVD y los propios proyectos:
- se mandaron las 86 dependencias de ejecución (`./mvnw dependency:list -DincludeScope=runtime`) a `POST /v1/querybatch`;
- solo se enviaron nombres y versiones de librerías públicas.

| Paso | Paquetes con avisos |
|---|:-:|
| Spring Boot 3.5.6 (antes) | 17 |
| Spring Boot **3.5.16** + `httpclient` 4.5.14 | 7 |
| + Tomcat 10.1.62, Jackson 2.21.9, Log4j 2.25.6 y commons-lang3 3.22.0 | **2** (Spring Framework) |

**Cambios en `pom.xml`:**
- **Spring Boot:** 3.5.6 → 3.5.16, el último parche de la rama 3.5.
- **jjwt:** 0.11.5 → 0.13.0. La API cambió y se ajustó `JwtService`. El algoritmo se fija en HS256: con `signWith(key)` solo, jjwt lo elegiría según el largo de la clave.
- **Versiones fijadas por propiedad:** `tomcat.version`, `jackson-bom.version`, `log4j2.version` y `commons-lang3.version`, con los parches de las vulnerabilidades críticas y altas de Tomcat y de las altas de Jackson. Al subir Spring Boot hay que revisar si siguen haciendo falta.
- **`httpclient`:** se fijaba en 4.5.14 por `cloudinary-http44` (CVE-2020-13956). Desde el retiro de Cloudinary (V62) ya no es una dependencia.

**Pendientes aceptados (no aplican a esta API):**

| Aviso | Componente | Por qué no aplica |
|---|---|---|
| GHSA-549f-4rpc-3rw9 | `spring-web` 6.2.19, `EscapedErrors` | Es para las vistas JSP con etiquetas de formulario. La API no tiene vistas |
| GHSA-j9f9-w8pj-32f8 | `spring-webmvc`, SSE con fragmentos | La API no usa Server-Sent Events ni `FragmentsRendering` |
| GHSA-pc63-qcmh-9cmg | `spring-webmvc`, `XsltView` | La API no usa XSLT |

Los tres están corregidos solo en Spring Framework 7.0.9, que llega con Spring Boot 4. Se buscaron en el código y en el `pom.xml` y no aparecen.

**Flyway:** sigue en 11.7.2, porque Spring Boot 3.5.16 no lo sube. El aviso de compatibilidad con MySQL > 8.1 continúa; no afecta a MySQL 8.0.

### 4.1 Imágenes

- **Validación en dos capas.** Spring rechaza rápido lo vacío, lo de más de 5 MB y lo que no tiene la firma binaria de JPEG, PNG o WebP. El servicio vuelve a validar: firma, cabecera IHDR de PNG, que sharp lea el mismo formato que dice la firma, sin animación, de 16 a 8000 px, hasta 40 megapíxeles y proporción de 10:1 como máximo. **El SVG se rechaza** por su firma, antes de llegar a sharp. Lo que se guarda es siempre un WebP recodificado, nunca el archivo subido.
- **Entrega:** `/media` responde con `Content-Type: image/webp`, `nosniff`, `X-Robots-Tag: noindex` y `Content-Security-Policy: default-src 'none'; sandbox`. Cualquier error es 404, sin distinguir causas.
- **Privacidad:** los retratos de personajes solo se entregan con una URL firmada (HMAC-SHA256, con `kid` para rotar las claves) que vence entre 12 y 24 h; nunca hay URL firmadas permanentes. La firma va en la query y el servicio no registra la query. Los avatares y portadas son públicos por UUID.
- **Sin acceso desde afuera a lo interno:** en producción Caddy publica solo `/media/*`; `/internal` responde 401 sin el token. El contenedor corre sin puertos publicados, con el sistema de archivos de solo lectura salvo el volumen, sin *capabilities* y con tope de memoria.
- **Abuso:** límite por IP en `/media` (600 por minuto) y en `/internal`; cola de procesamiento con tope (2 a la vez, 10 en espera; después, 503) y tiempo máximo por imagen.
- **Migración desde Cloudinary (SSRF, ya retirada):** el comando, que existió hasta V62, solo descargaba de `https://res.cloudinary.com/{CLOUDINARY_CLOUD_NAME}/image/upload/…` (host exacto, sin usuario, puerto, query, `..` ni codificaciones), sin seguir redirecciones y hasta 10 MB.

## 6. Matriz de amenazas

Probabilidad e impacto se estiman después de las defensas: **A** alta · **M** media · **B** baja.

| # | Amenaza | Defensas | Prueba | Riesgo residual |
|---|---|---|---|:-:|
| T1 | **Robo de sesión por XSS** | Cookie `HttpOnly`; CSP con nonce y `strict-dynamic`; sin sinks peligrosos; React escapa el texto | SE-01, SH-01, SH-07 | B |
| T2 | **CSRF** (una página ajena dispara escrituras con la cookie) | `SameSite=Lax`; token *double submit*; CORS con un origen único que rechaza `Origin` ajenos | SE-02, SH-05, SH-06 | B |
| T3 | **Fuerza bruta en el login** | 30 intentos por IP cada 10 min; 5 fallidos por email cada 15 min; 429 con `Retry-After`; BCrypt | SE-05, `AuthRateLimiterTest` | B. Con varios servidores, el límite es por instancia |
| T4 | **Token robado o reutilizado** | Vence en 1 h; revocación por `token_version` al hacer logout o baja; firma HS256 verificada; rechaza `alg: none` y contenido alterado | AU-08, SE-03, SE-JWT, E-03b | B |
| T5 | **IDOR** (ver o tocar datos de otra campaña o usuario) | `CampaignAccessService` y `requireEditable` en cada endpoint; ids ajenos dan 403 o 404 | CA-*, PE-*, CO-* | B |
| T6 | **Enumeración de usuarios o emails** | Miembros por `user_code`; ningún email ajeno en las respuestas; login con mensaje genérico | CA-07, CA-08, AU-05 | **M**: el registro dice si un email existe (S8). Cerrarlo exige verificar el email por correo |
| T7 | **Escalada de privilegios** | El rol sale de la base; `PATCH /me` no acepta `role` ni `email`; `@PreAuthorize` en la administración | US-02, US-04, E-02 | B |
| T8 | **Subida de archivos maliciosos** | 5 MB; firma binaria en Spring y en el servicio; SVG rechazado; sharp con límites de píxeles; se guarda solo un WebP recodificado y sin metadatos; `/media` con CSP `sandbox` y `nosniff` | `ImageFileValidatorTest`, `ImageUploadIT`, `image-service` (`security.test.ts`, `validator.test.ts`) | B |
| T9 | **Inyección SQL** | JPQL, Criteria y `JdbcTemplate` con parámetros; nunca SQL concatenado | Revisión de código | B |
| T10 | **Clickjacking** | `frame-ancestors 'none'` y `X-Frame-Options: DENY` en el front y en la API | SH-03, SH-08 | B |
| T11 | **Fuga de información en errores** | El handler no devuelve mensajes internos; los errores no previstos dan un 500 genérico con log | ER-01..03, ER-05. ER-04 (500 genérico) se revisó a mano | B |
| T12 | **Denegación de servicio por cuerpos o listas enormes** | `@Size` en los textos; páginas de 100 como máximo; multipart de 5 MB; búsqueda de conjuros con `limit` (Fase 6) | CO-09b, CO-12, CO-14, PE-07 | **M**: sin `limit`, la búsqueda y la lista por clase siguen devolviendo todo (la administración lo necesita); no hay límite general por IP (va en el proxy, Fase 8) |
| T13 | **Dependencias vulnerables** | `npm audit` en 0; OSV sin avisos aplicables | Esta sección | B. Requiere revisarlo de nuevo en cada actualización |
| T14 | **Secretos expuestos** | `.env` fuera de git; `.env.example` sin valores | Escaneo del árbol (Fase 1) | B. Los secretos se rotan si alguna vez se versionan por error |
| T15 | **Intercepción en tránsito** | HSTS; cookies `Secure` con `AUTH_COOKIE_SECURE=true` | SH-04 | **M** hasta la Fase 8: HTTPS en el proxy y `useSSL` en la conexión a MySQL (S15) |
| T16 | **Acceso a imágenes privadas** | URL firmada que vence (12 a 24 h); PNJ oculto sin URL; errores de `/media` siempre 404 | `ImageUrlSignerTest`, `ImageServiceContractIT`, `image-service` (`security.test.ts`) | B. Una URL firmada filtrada sirve hasta que vence |
| T17 | **SSRF en la migración de imágenes** | Solo la cuenta propia de Cloudinary, sin redirecciones, tope de 10 MB | `LegacyUrlPolicyTest` (24 casos) y `HttpLegacyImageDownloaderTest`, mientras existió | — (retirado en V62 junto con el migrador) |

## 7. Pendientes de seguridad

| Prioridad | Pendiente | Responsable |
|---|---|---|
| ✅ Hecho (Fase 8) | HTTPS, cookies `Secure`, `CORS_ALLOWED_ORIGINS` con el dominio real y MySQL con TLS en producción (`deploy/`, `application-prod.properties`) | Fase 8 |
| Importante | Límite general de peticiones por IP en el proxy (Caddy o Nginx) | Fase 8 |
| ✅ Hecho (Fase 6) | Limitar `GET /api/magic/spells`: parámetro `limit` y `X-Total-Count` | Fase 6 |
| Recomendado | Verificación de email al registrarse, que cierra S8 | Futuro |
| Recomendado | Mover el límite de intentos a Redis si hay más de un servidor del backend | Futuro |
| Futuro | Spring Boot 4 / Spring Framework 7, que cierra los 3 avisos no aplicables; sacar los overrides de versión | Futuro |
