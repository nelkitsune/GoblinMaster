# Auditoría de Goblin Master — Fase 1: informe inicial

| | |
|---|---|
| **Fecha** | 2026-12-05 |
| **Alcance** | `GoblinMaster/` (API Spring Boot) y `globinMasterFront/` (Next.js) |
| **Estado** | Análisis. Todavía no se corrigió nada |
| **Método** | Lectura del código, `npm audit`, `mvn versions:display-dependency-updates`, búsqueda de secretos en los archivos y verificación manual de los hallazgos principales |

Las rutas Java son relativas a `src/main/java/ar/utn/tup/goblinmaster/`.

## 1. Estado general

La aplicación compila, arranca y cumple sus funcionalidades principales:
- autenticación;
- campañas con código de invitación;
- personajes y experiencia;
- compendio bilingüe con 1683 conjuros, 227 dotes y 151 reglas;
- contenido casero;
- administración;
- gestor de iniciativa.

La arquitectura es clara. El backend está organizado por funcionalidad, con DTOs, un `CampaignAccessService` que centraliza los permisos de campaña y el esquema definido solo por Flyway con `ddl-auto=validate`. El frontend tiene un kit de UI propio, un cliente HTTP único y manejo de errores centralizado.

Hay cuatro carencias principales:

1. **Seguridad de la sesión y dependencias vulnerables.** Next.js tiene vulnerabilidades críticas conocidas y el JWT está en `localStorage`.
2. **Casi no hay pruebas automatizadas.** El frontend no tiene ninguna y el backend no tiene tests de controladores ni de seguridad.
3. **Faltan derechos del usuario sobre sus datos**, como borrar su cuenta, y algunos controles de privacidad entre usuarios.
4. **No hay nada preparado para producción ni documentación legal.**

## 2. Hallazgos

Gravedad: **C** crítico · **A** alto · **M** medio · **B** bajo.

### 2.1 Seguridad

| # | Grav. | Hallazgo | Evidencia | Propuesta |
|---|:-:|---|---|---|
| S1 | **C** | **Next.js 15.5.6 tiene vulnerabilidades conocidas**, entre ellas RCE en el protocolo *flight* de React (GHSA-9qr9-h5gf-34mp) y RCE en la API de optimización de imágenes (GHSA-2464-fhr4-w9xw, GHSA-2xp9-vwfh-vxw4). En total, `npm audit` informa **2 críticas, 11 altas y 3 moderadas** | `npm audit` | Actualizar a `next@15.5.29`, la última 15.5.x, que corrige todas sin cambiar de versión mayor. Actualizar también `axios` a 1.22 y ejecutar `npm audit fix` sobre las dependencias transitivas |
| S2 | **C** | **Los secretos reales están en el historial de git.** La copia `D:\Portfolio\GoblinMasterFinal_backup_2026-12-04\GoblinMaster` incluye `.git` y un `application.properties` con el secreto JWT y la clave de Cloudinary en texto plano. El repositorio actual ya no los tiene en sus archivos | búsqueda en el respaldo | **Lo tiene que hacer el usuario:** rotar `JWT_SECRET` y las credenciales de Cloudinary. Si el repositorio es o va a ser público, limpiar el historial (`git filter-repo` o BFG) y borrar o proteger la carpeta de respaldo |
| S3 | **C** | **El JWT está en `localStorage`** con la clave `token`, y no hay CSP. Cualquier XSS, propio o de una dependencia, puede robar la sesión | `front src/lib/http.ts:19,27`, `src/store/useAuthStore.ts:41`, `next.config.ts` sin `headers()` | Pasar la sesión a una cookie `HttpOnly; SameSite=Lax; Secure`, con el backend detrás de un *rewrite* de Next para que sea del mismo origen. Agregar CSRF *double-submit* y cabeceras de seguridad (decisión del usuario) |
| S4 | **A** | **Se pueden obtener los emails de todos los usuarios.** El OWNER agrega a cualquier usuario activo con solo su `userId`, sin que lo acepte (`CampaignService.java:130-139`). Después, `listMembers` devuelve el email de cada miembro (`:116-126`). Probando ids sucesivos se pueden obtener todos | código | Agregar miembros por `user_code`, el código que comparte el propio usuario, y devolver el email solo al propio usuario |
| S5 | **M** | Todos los miembros ven el email del dueño y el de los demás miembros | `CampaignService.java:123,257` | Igual que S4 |
| S6 | **M** | `CharacterService.resolveAssignedUser` responde distinto según si el usuario existe, así que permite enumerar ids | `characters/CharacterService.java:180-184` | Exigir que el usuario asignado sea miembro de la campaña |
| S7 | **M** | No hay límite de intentos en `/auth/login` ni `/auth/register`, lo que deja abierta la fuerza bruta | — | Limitar por IP y por email (bucket4j) y responder 429 |
| S8 | **M** | El registro responde 409 cuando el email ya existe, así que revela qué emails están registrados. El login sí usa un mensaje genérico | `users/UserService.java:136` | Riesgo aceptable y común; se documenta. Se mitiga con S7 |
| S9 | **M** | Los JWT no se pueden revocar: el logout no invalida el token, que sigue valiendo hasta su expiración (1 h) | `auth/JwtService.java` | Agregar `users.token_version` (V50) y un claim `tv`, y un `POST /auth/logout` |
| S10 | **M** | Las subidas solo validan el `Content-Type` que manda el cliente, no el contenido real | `common/cloudinary/CloudinaryService.java:69-77` | Validar los *magic bytes* de JPEG, PNG y WebP |
| S11 | **M** | Las `IllegalArgumentException` y `IllegalStateException` se responden con 400 y su mensaje original. Algunos mensajes internos, como los errores de Cloudinary, llegan al cliente y un error de servidor queda reportado como 400 | `common/web/GlobalExceptionHandler.java:64-76` | Usar excepciones de negocio propias con clave i18n. Para todo lo demás, responder 500 genérico y registrarlo en el log |
| S12 | **B** | Un anónimo que pide `/{id}/translations` recibe 403 en lugar de 401 | `rules/RuleService`, `FeatsServiceImpl`, `SpellServiceImpl` | Responder 401 |
| S13 | **B** | El login no pasa el email a minúsculas y el registro sí. Hoy funciona solo porque la collation de MySQL no distingue mayúsculas | `auth/AuthService.java:46` | Normalizar en los dos |
| S14 | **B** | Los textos largos (`description`, LONGTEXT) no tienen tamaño máximo en los DTO, así que aceptan cuerpos enormes | `*TextDto` | Agregar `@Size` |
| S15 | **B** | La URL de MySQL de ejemplo usa `useSSL=false&allowPublicKeyRetrieval=true`, y `docker-compose` publica el puerto 3307 en todas las interfaces | `.env.example`, `docker-compose.yml:12` | Válido para desarrollo. Producción necesita su propia configuración (Fase 8) |
| S16 | **B** | jjwt 0.11.5 usa una API deprecada; la última versión es 0.13 | `pom.xml` | Actualizar |

**Lo que ya está bien:**
- BCrypt para las contraseñas.
- Contraseñas de 8 a 100 caracteres con mayúscula, minúscula y dígito.
- Mensaje de login genérico.
- Sesión STATELESS.
- CORS con orígenes explícitos.
- Los permisos se resuelven con el rol guardado en la base, no con el del token.
- `PATCH /users/me` no permite cambiar el rol ni el email.
- No hay Actuator expuesto, ni `dangerouslySetInnerHTML`, ni secretos en los archivos actuales.
- `.gitignore` cubre `.env` y `.env.local`.
- Las consultas usan JPQL o Criteria con parámetros, sin SQL armado concatenando texto.

### 2.2 Autorización y reglas de negocio

| # | Grav. | Hallazgo | Evidencia | Propuesta |
|---|:-:|---|---|---|
| N1 | **M** | Una campaña archivada se sigue pudiendo modificar: se puede registrar XP, sumar personajes y habilitar homebrew. Solo se bloquea unirse por código | `campaigns/CampaignAccessService.java:44-57` | Hacer que las escrituras exijan una campaña activa. Reactivar sigue permitido |
| N2 | **M** | El OWNER puede reasignar el personaje de un jugador a cualquier usuario y borrarlo de forma global, no solo quitarlo de su campaña | `characters/CharacterService.java:193` | Limitar la reasignación a miembros de la campaña. Que el GM edite PG e iniciativa se mantiene, porque es parte de la funcionalidad |
| N3 | **B** | Un ADMIN puede editar el homebrew ajeno en conjuros y dotes, pero no en reglas | `rules/RuleService.java:150-158` | Aplicar el mismo criterio en las tres |
| N4 | **B** | Un jugador no puede abandonar una campaña, y el código de invitación no se puede regenerar | — | Agregar los dos endpoints |

### 2.3 Datos personales y base de datos

| # | Grav. | Hallazgo | Evidencia | Propuesta |
|---|:-:|---|---|---|
| D1 | **A** | **El usuario no puede borrar su cuenta.** El ADMIN solo puede desactivarla (`active=false`), y el avatar queda en Cloudinary. Esto va contra el derecho de supresión (Ley 25.326, art. 16) | `users/UserController.java`, `UserService.java:114-121` | `DELETE /api/users/me` con confirmación de contraseña: anonimiza los datos, borra el avatar y revoca los tokens. Qué hacer con las campañas que dirige y con su homebrew queda para decidir en la Fase 4 |
| D2 | **M** | Varias FK hacia `users` y `campaigns` no tienen `ON DELETE`, así que bloquean un borrado físico | V2, V21, V23, V24, V36 | La baja anonimiza en lugar de borrar, así que no hace falta cambiar estas FK. Se revisa en la Fase 5 |
| D3 | **M** | Hay consultas N+1: prerrequisitos en la página de dotes, `owner` en el listado de campañas, y `CampaignMember` con relaciones EAGER. El conteo de miembros carga la lista entera | `feats/mapper/FeatsMapper.java:46-69`, `CampaignMember.java:15,18`, `CampaignService.java:231,263,361` | `hibernate.default_batch_fetch_size`, relaciones LAZY y una consulta `count` |
| D4 | **B** | Algunos endpoints devuelven listas sin paginar. El más pesado es `GET /api/magic/spells`, que con `official=true` trae ~1700 conjuros | `magic/controller/SpellController.java:28` | Limitar o paginar sin romper el front (Fase 6) |
| D5 | **B** | Las búsquedas `LIKE '%x%'` no pueden usar índices | `SpellRepository.java:23`, `FeatSpecifications.java:38` | Con ~3400 filas no hace falta optimizarlo; se documenta |
| D6 | **B** | `users` no tiene `created_at` | — | Agregarlo en V50 |

**Verificado el mismo día:** V1–V49 se aplican sobre una base vacía (MySQL 8.0, base temporal `gm_fresh`) y Hibernate valida el esquema. El importador es idempotente.

**Datos personales que se guardan:**
- email, username, hash de la contraseña, rol, `user_code`, biografía, avatar (URL y `public_id`) e idioma;
- `display_name` en los participantes del registro de XP.

No se guardan IPs, user agents ni ningún tipo de rastreo.

### 2.4 Pruebas

| # | Grav. | Hallazgo | Propuesta |
|---|:-:|---|---|
| T1 | **A** | El frontend no tiene ningún framework de tests | Vitest + Testing Library y Playwright (Fases 2 y 3) |
| T2 | **A** | El backend tiene 5 clases de tests unitarios (19 tests), que cubren permisos de campaña, IDOR de personajes, i18n y el importador. No hay tests de controladores, seguridad, JWT ni repositorios. `contextLoads` necesita MySQL y el `.env` | Testcontainers MySQL, MockMvc y JaCoCo |

### 2.5 Frontend: calidad, accesibilidad y UX

| # | Grav. | Hallazgo | Evidencia | Propuesta |
|---|:-:|---|---|---|
| F1 | **M** | No hay `middleware.ts`: la protección de rutas es solo del lado del cliente | — | Agregar el middleware cuando la sesión pase a cookie (S3). La seguridad real ya está en el backend |
| F2 | **M** | Contraste: `ink-faint` (#6c725f) sobre `parchment` (#ede8d3) da ~4.1:1, por debajo de WCAG AA (4.5:1). `brass` como color de texto probablemente tampoco llega | `src/app/globals.css` | Medir con axe en la Fase 6 y ajustar los tokens |
| F3 | **M** | La UI usa nombres de Paizo que son **Product Identity**: Seelah y Ezren (iconos), *Rise of the Runelords* y Varisia (ambientación) | `messages/*.json` (`home.sample`, `campaignForm`) | Reemplazarlos por ejemplos propios |
| F4 | **B** | Hay código muerto en `src/api`, por ejemplo `deleteCampaign`, `getCharacter` y las funciones de homebrew de dotes duplicadas. También helpers duplicados: `normalize` y la lógica de copiar código | ver el informe del front | Limpiarlo |
| F5 | **B** | Las imágenes de Cloudinary se cargan con `<img>` | 5 archivos | Pasar a `next/image` cuando convenga (Fase 6) |
| F6 | **B** | El modal no marca el resto de la página como `inert` | `components/ui/Modal.tsx` | Agregarlo |
| F7 | **M** | *(Fase 3)* Al iniciar sesión en un navegador nuevo, la cookie toma el idioma del perfil pero la pantalla no cambia hasta recargar | `AuthHydration.tsx` (`router.refresh`) contra `login/page.tsx` (`router.replace`); E2E E-05 | Aplicar el idioma del perfil antes de redirigir, o redirigir con navegación completa |
| F8 | **M** | *(Fase 3)* El `<input type="file">` del avatar en `/perfil` no tiene etiqueta (axe `label`, crítico) | `src/app/perfil/page.tsx`; E2E E-10 | `aria-label` o `aria-hidden`, porque se activa con el botón "Cambiar foto" |
| F9 | **A** | *(Fase 3)* **El menú móvil no se ve:** se abre con 1 px de alto, así que en el celular no se puede navegar con él | `components/layout/NavBar.tsx`: el `backdrop-blur` del `<header>` vuelve al header el contenedor del panel `fixed`; E2E E-09 y captura en Pixel 7 | Sacar el panel del `<header>` (o el blur del header) |

**Lo que ya está bien:**
- Foco atrapado en los modales y Esc para cerrarlos.
- Etiquetas y `aria-describedby` en los formularios.
- Enlace para saltar al contenido.
- `IconButton` exige una etiqueta.
- No hay `console.*` ni TODO en el código.
- Las fuentes se sirven desde el propio dominio (`next/font`).
- No hay analytics ni scripts de terceros.

### 2.6 Dependencias

| Paquete | Actual | Recomendado | Motivo |
|---|---|---|---|
| `next` / `eslint-config-next` | 15.5.6 | **15.5.29** | Vulnerabilidades críticas (S1). Pasar a 16.x es un cambio mayor y no hace falta |
| `axios` | 1.12.2 | 1.22.0 | 2 vulnerabilidades altas (SSRF por NO_PROXY y *prototype pollution*) |
| transitivas (`cross-spawn`, `form-data`, `minimatch`, `postcss`, `sharp`, …) | — | `npm audit fix` | Altas y moderadas |
| Spring Boot | 3.5.6 | **3.5.16** | Últimos parches de la rama 3.5. Spring Boot 4 es un cambio mayor y no hace falta |
| jjwt | 0.11.5 | 0.13.0 | API deprecada |
| Flyway | 11.7.2 (gestionado por Boot) | lo que traiga Boot 3.5.16 | Avisa que soporta MySQL hasta 8.1 |
| cloudinary-http44 | 1.39.0 | se mantiene | `http5` 2.x cambia la API; no hay vulnerabilidades conocidas |

### 2.7 Producción y operación

| # | Grav. | Hallazgo | Propuesta |
|---|:-:|---|---|
| P1 | **M** | No hay Dockerfile, perfil de producción, logging configurado, health check ni copias de seguridad | Fase 8 (✅ hecho, ver 4.4) |
| P2 | **M** | No hay cabeceras de seguridad (CSP, HSTS, `frame-ancestors`) | Fase 5 |
| P3 | **B** | No se puede crear el primer ADMIN desde la aplicación; se hace con SQL (documentado) | Se mantiene así y se documenta |

### 2.8 Legal

| # | Grav. | Hallazgo | Propuesta |
|---|:-:|---|---|
| L1 | **A** (bloquea la publicación) | No hay términos y condiciones, política de privacidad ni aviso de propiedad intelectual | Fase 7 |
| L2 | **A** (bloquea la publicación) | Uso de contenido y marcas de Paizo con posible fin comercial. El texto de PF1 se importó bajo OGL 1.0a, pero el nombre "Pathfinder" y la Product Identity requieren licencia | Investigarlo en la Fase 7 y marcarlo para revisión legal |

## 3. Orden de corrección

1. **Urgente, antes de cualquier otra cosa:** S1 (actualizar Next y axios). Lo de S2 lo tiene que hacer el usuario.
2. **Fase 4:** F9, S3, S4–S6, D1, S7, S9, N1, S10, S11, F7 y después los medios y bajos.
3. **Fase 5:** D2, cabeceras de seguridad y dependencias del backend.
4. **Fase 6:** F2, F5, F6, F8 y D4.
5. **Fase 7:** L1 y L2. **Fase 8:** P1.

## 4. Estado después de la Fase 4 (2026-12-05)

Cada corrección tiene un test que antes fallaba, o uno nuevo, y hoy pasa. El detalle está en `docs/testing.md` de cada proyecto.

| Hallazgo | Estado | Cómo se resolvió |
|---|:-:|---|
| S1 | ✅ | `next@15.5.29` y `axios@1.22.0` (parche urgente, antes de la Fase 2) |
| S2 | ⏳ usuario | Rotar `JWT_SECRET` y las credenciales de Cloudinary y limpiar el historial de git |
| S3 | ✅ parcial | La sesión pasa a la cookie `HttpOnly` `gm_session`, con CSRF *double submit* (`XSRF-TOKEN` / `X-XSRF-TOKEN`) y proxy de Next para que todo sea del mismo origen. La CSP queda para la Fase 5 |
| S4 | ✅ | Los miembros se agregan por `userCode`, no por `userId` |
| S5 | ✅ | El email solo aparece en la fila propia; `ownerEmail` ya no existe |
| S6 / N2 | ✅ | Solo se asigna un personaje a uno mismo o a quien juega en una campaña del director; si no, 404 como si no existiera |
| S7 | ✅ | `AuthRateLimiter`: logins por IP (30 cada 10 min), fallidos por email (5 cada 15 min) y registros por IP (10 por hora), con 429 y `Retry-After`. En memoria: alcanza con una instancia |
| S8 | ⏳ aceptado | El registro sigue respondiendo 409 con un email repetido. Cerrarlo del todo exige verificar el email por correo, que hoy no existe. El límite de registros por IP lo vuelve lento de explotar. Se retoma en el informe final |
| S9 | ✅ | V50 `users.token_version`, que el JWT lleva como `tv`. `POST /auth/logout` y la baja lo incrementan y cierran la sesión en todos los dispositivos |
| S10 | ✅ | Se validan los *magic bytes* de JPEG, PNG y WebP |
| S11 | ✅ | `BadRequestException` para los errores de negocio. El resto responde 400 o 500 genérico, con log |
| S12 | ✅ | 401 para anónimos |
| S13 | ✅ | Login con el email en minúsculas |
| S14 | ✅ | `@Size` en los textos largos: 16.000 caracteres en columnas `TEXT` y 50.000 en `LONGTEXT` |
| S15, S16 | ➡️ Fase 5 / 8 | |
| N1 | ✅ | Campaña archivada de solo lectura (409) hasta reactivarla. La UI oculta los controles |
| N3 | ✅ | El ADMIN modera reglas caseras igual que conjuros y dotes |
| N4 | ✅ | `POST /campaigns/{id}/leave` y `POST /campaigns/{id}/join-code`, con botones en la ficha de la campaña |
| D1 | ✅ | `DELETE /api/users/me` con contraseña. Decisiones del usuario: las campañas se transfieren al jugador más antiguo o se archivan, y el homebrew se borra. Anonimiza, borra el avatar y cierra la sesión. "Zona de peligro" en `/perfil` |
| D3 | ✅ parcial | `default_batch_fetch_size=50`, `CampaignMember` en `LAZY` y conteo de miembros con `COUNT`. Se mide en la Fase 6 |
| D6 | ✅ | V50 `users.created_at` |
| PE-07 | ✅ | `max-page-size=100` |
| F1 | ✅ | `src/middleware.ts` redirige al login desde el servidor |
| F3 | ✅ | Seelah, Ezren, *Rise of the Runelords* y Varisia reemplazados por ejemplos propios |
| F4 | ✅ | Borradas las funciones sin uso del front: las tres de dotes en campañas (las reemplazó `campaignHomebrewApi`) y `getBySpellClassAndLevel`. Quedan `deleteCampaign`, `getCharacter` y `deleteCharacter`, que corresponden a endpoints vigentes. `normalize` y la copia al portapapeles se unificaron (`lib/text.ts` y `useCopyToClipboard`) |
| F7, F8, F9 | ✅ | Idioma del perfil al iniciar sesión, etiqueta del input del avatar y menú móvil |
| D2, D4, D5, F2, F5, F6, P1, P2, L1, L2 | ➡️ | Fases 5 a 8, según la sección 3 |

### 4.1 Estado después de la Fase 5 (2026-12-05)

El detalle está en [`../seguridad.md`](../seguridad.md).

| Hallazgo | Estado | Cómo se resolvió |
|---|:-:|---|
| S3 | ✅ | La parte que faltaba: CSP con nonce por petición y `'strict-dynamic'` en el front (`src/middleware.ts`, `src/lib/csp.ts`) y `default-src 'none'` en la API. El E2E SH-07 recorre 9 páginas sin violaciones de CSP |
| S14 | ✅ | Ahora con test (CO-09b) |
| S15 | ➡️ Fase 8 | Perfil de producción con MySQL por SSL y el puerto sin publicar |
| S16 | ✅ | jjwt 0.13.0, con el algoritmo HS256 fijo. Tests nuevos para `alg: none` y para el contenido alterado |
| D2 | ✅ sin cambios | Revisadas las 31 FK: las de `NO ACTION` son a propósito (las campañas se archivan, los usuarios se anonimizan y una dote que es prerrequisito da 409) |
| D5 | ✅ documentado | `LIKE '%x%'` sobre ~3750 filas: no se optimiza |
| P2 | ✅ | HSTS, `nosniff`, `X-Frame-Options`, `Referrer-Policy`, `Permissions-Policy` y COOP en el front; equivalentes en la API; sin `X-Powered-By` |
| 2.6 | ✅ | `npm audit` en 0 (override de `postcss` dentro de Next). Spring Boot 3.5.16, más Tomcat, Jackson, Log4j, commons-lang3 y `httpclient` parcheados: el análisis OSV pasó de 17 paquetes con avisos a 2, cuyos 3 avisos no aplican (vistas JSP, SSE y XSLT) |
| Nuevo | ✅ | V51: CHECK de iniciativa base, tope de XP por sesión y `token_version` no negativo |
| Nuevo (hallado al probar) | 📄 | **CORS no puede quedar solo para desarrollo:** detrás del proxy de Next, el backend recibe el `Origin` del navegador y trata cada escritura como de otro origen. `CORS_ALLOWED_ORIGINS` tiene que contener el origen público del front |

### 4.2 Estado después de la Fase 6 (2026-12-05)

El detalle está en [`globinMasterFront/docs/rendimiento-accesibilidad.md`](../../../globinMasterFront/docs/rendimiento-accesibilidad.md).

| Hallazgo | Estado | Cómo se resolvió |
|---|:-:|---|
| F2 | ✅ | `ink-faint` = `#5f6551` (≥ 4,77:1) y `brass-deep` = `#7a5d1c` (4,91:1 sobre `brass-soft`); el texto claro va sobre `brass-deep` (5,84:1). E-10 pasa con 0 violaciones en 13 vistas y ya no lleva `test.fail()` |
| F5 | ✅ | `next/image` con loader de Cloudinary: ancho justo, `f_auto` y `q_auto` desde su CDN, sin usar el optimizador de Next |
| F6 | ✅ | El modal deja `inert` el resto de la página, menos los avisos |
| D3 | ✅ medido | `QueryCountIT`: las consultas no crecen con las filas. La prueba de control (sin carga por lotes) lo hace fallar |
| D4 | ✅ | `GET /api/magic/spells?limit=` (1 a 200) con `X-Total-Count` y los nombres que empiezan con `q` primero. `/conjuros` pide 50: `q=a` pasa de 145 KB a 6 KB comprimidos. Sin `limit`, la respuesta no cambia |
| Nuevo | ✅ | LCP de 4 s en la ficha en móvil: las fichas de conjuros, dotes y reglas se renderizan en el servidor (1,0 s) y tienen título propio |
| Nuevo | ✅ | CLS de 0,10–0,16 por el footer que bajaba al llegar los datos: `main` con alto mínimo |
| Nuevo | ✅ | Los metadatos iban al final del HTML (Next 15 los manda por streaming): `htmlLimitedBots` los pone en el `<head>`. SEO de 90 a 100 |
| Nuevo | ✅ | Orden de títulos (`EmptyState` y paneles de la campaña en `h2`) y `input` de la portada sin etiqueta |

### 4.3 Estado después de la Fase 7 (2026-12-05)

El detalle está en [`docs/legal.md`](../legal.md).

| Tema | Estado |
|---|---|
| Borradores legales | ✅ Seis documentos en `globinMasterFront/content/legal/es/`, publicados en `/legal`, con los datos faltantes como `[COMPLETAR]` y notas para el abogado |
| Aceptación en el registro | ✅ Casilla obligatoria; el backend exige `acceptTerms` y guarda versión y fecha (V52) |
| Contenido de Paizo (Product Identity en la UI) | ✅ Corregido en la Fase 4. Se agregó el aviso textual de la Community Use Policy (versión 2024) en el pie y en `ATTRIBUTION.md` |
| Cookies | ✅ Solo necesarias; sin banner. `NEXT_LOCALE` con `Secure` en HTTPS |
| Licencias de dependencias | ✅ Relevadas; nada incompatible con un servicio web. Falta la licencia del código propio |
| **Bloqueantes legales** | ⛔ Datos del titular, revisión de un abogado, sección 15 de la OGL (124 libros fuente), inscripción en la AAIP y transferencias internacionales. Si se cobra, hace falta una licencia comercial de Paizo |

### 4.4 Estado después de la Fase 8 (2026-12-05)

> El cierre de la auditoría (Fase 9), con el estado final de cada hallazgo y la checklist de publicación, está en [`informe-final.md`](informe-final.md).

El detalle está en [`docs/despliegue.md`](../despliegue.md) y [`docs/variables-entorno.md`](../variables-entorno.md).

| Tema | Estado |
|---|---|
| P1: Dockerfile, perfil de producción, logs, health check y copias | ✅ Imágenes del backend (JRE 21) y del front (standalone), las dos sin `root`. Perfil `prod` con logs JSON, cookies `Secure`, cabeceras del proxy y apagado ordenado. Actuator solo con `health`, sin detalles. `backup.sh` y `restore.sh` con rotación y comprobación |
| Despliegue de ejemplo | ✅ `deploy/docker-compose.prod.yml`: Caddy (HTTPS automático) → front → backend → MySQL con TLS obligatorio. Solo Caddy publica puertos; la base está en una red aparte; logs con tope |
| `XSRF-TOKEN` sin `Secure` detrás del proxy | ✅ Corregido: ahora depende de `app.auth.cookie-secure` y no de si la petición llegó por https al backend (PR-03) |
| Límite de intentos detrás del proxy | ✅ Probado: Caddy reemplaza un `X-Forwarded-For` falso por la IP real |
| Importación en producción | ✅ `--exit-after-import` para correrla como tarea puntual |
| Prueba de punta a punta | ✅ Compose completo levantado en local (proyecto aparte, sin tocar la base de desarrollo) y desmontado después |
| No se desplegó | Por decisión: falta el servidor, el dominio y los bloqueantes legales |

## 5. Pruebas

La matriz, la infraestructura y los resultados de las Fases 2 y 3 están en `docs/testing.md` de cada proyecto. Las pruebas confirmaron S4, S5, S6/N2, S10, S12, N1 y el límite de paginación, y encontraron tres problemas nuevos del front: F7, F8 y F9.
