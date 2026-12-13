# Variables de entorno

Referencia de todas las variables del proyecto (Fase 8, 2026-12-05). Ninguna se versiona con su valor real: en desarrollo van en `GoblinMaster/.env` (plantilla `.env.example`) y en producción en `deploy/.env.production` (plantilla `deploy/.env.production.example`). Cómo se despliega: [`despliegue.md`](despliegue.md).

**Leyenda:** **S** = secreto (nunca a un repositorio, log ni captura) · **Oblig.** = sin ella no arranca.

## Backend (Spring Boot)

| Variable | Oblig. | S | Por defecto | Qué hace |
|---|---|---|---|---|
| `SPRING_PROFILES_ACTIVE` | Prod. | | — | `prod` activa `application-prod.properties`: cookies `Secure`, logs JSON, cabeceras del proxy, sin valores por defecto inseguros |
| `DB_URL` | En `prod` | | Desarrollo: `localhost:3307` sin SSL | URL JDBC. En producción con `sslMode=REQUIRED` (el compose la arma sola) |
| `DB_USERNAME` | Sí | | — | Usuario de MySQL de la aplicación (no `root`) |
| `DB_PASSWORD` | Sí | **S** | — | Su contraseña |
| `JWT_SECRET` | Sí | **S** | — | Firma las sesiones (HS256). Al menos 32 bytes al azar. Cambiarlo cierra todas las sesiones |
| `JWT_EXPIRATION_MS` | | | `3600000` (1 h) | Duración de la sesión |
| `IMAGE_SERVICE_URL` | | | `http://localhost:3100` | URL interna del servicio de imágenes (`image-service`). En el compose, `http://images:3100` |
| `IMAGE_SERVICE_TOKEN` | Sí | **S** | — | Token con el que Spring llama a `/internal/*` del servicio. Igual en los dos; 32+ caracteres |
| `IMAGE_URL_SIGNING_KEYS` | Sí | **S** | — | Claves de las URL firmadas de personajes, `kid:secreto[,kid:secreto]`; firma la primera. Iguales en los dos; 32+ caracteres cada secreto |
| `IMAGE_CLEANUP_ENABLED` | | | `true` | Barrido cada 10 min: reintenta borrados pendientes y descarta subidas a medias de más de 1 h |
| `IMAGE_ORPHAN_SWEEP_ENABLED` | | | `false` (`true` en el compose de producción) | El barrido también borra del servicio los archivos que la base no conoce. **Solo con un servicio exclusivo de esa base**: si desarrollo y E2E comparten el servicio, cada backend borraría las imágenes del otro |
| `CORS_ALLOWED_ORIGINS` | En `prod` | | `http://localhost:3000` | Origen público del front (separados por coma). Hace falta también en producción: el proxy de Next reenvía el `Origin` del navegador |
| `AUTH_COOKIE_SECURE` | | | `false` (`true` en `prod`) | Marca `gm_session`, `gm_auth` y `XSRF-TOKEN` como `Secure` |
| `LEGAL_TERMS_VERSION` | | | `2026-12-12` | Versión de los Términos que se guarda al registrarse. Tiene que coincidir con la fecha de los documentos legales |
| `RATE_LIMIT_LOGIN_PER_IP` | | | `30` | Inicios de sesión por IP cada 10 min |
| `RATE_LIMIT_LOGIN_FAILURES_PER_EMAIL` | | | `5` | Intentos fallidos por email cada 15 min |
| `RATE_LIMIT_REGISTER_PER_IP` | | | `10` | Registros por IP por hora |
| `RATE_LIMIT_DICE_PER_MINUTE` | | | `120` | Tiradas de dados por IP por minuto (la tirada general es pública) |
| `SERVER_PORT` | | | `8080` | Puerto del backend |
| `JPA_SHOW_SQL` | | | `false` | Muestra el SQL en el log (solo desarrollo; en `prod` siempre `false`) |
| `JAVA_TOOL_OPTIONS` | | | vacío | Opciones de la JVM, por ejemplo `-XX:MaxRAMPercentage=60` |

## Frontend (Next.js)

| Variable | Cuándo | Por defecto | Qué hace |
|---|---|---|---|
| `BACKEND_URL` | Al compilar **y** al arrancar | `http://localhost:8080` | Destino de los `rewrites` de `/api` y `/auth`. En el compose, `http://api:8080` (argumento del build) |
| `IMAGE_SERVICE_URL` | Al compilar **y** al arrancar | `http://localhost:3100` | Destino del `rewrite` de `/media/*` (imágenes propias). En producción `/media` lo resuelve Caddy antes de llegar a Next |
| `NEXT_STANDALONE` | Al compilar | — | `1` genera la salida `standalone` (lo usa el Dockerfile) |
| `NEXT_DIST_DIR` | Al compilar | `.next` | Carpeta del build (los E2E usan `.next-e2e`) |
| `PORT`, `HOSTNAME` | Al arrancar | `3000`, `0.0.0.0` en la imagen | Dónde escucha el servidor standalone |
| `NEXT_PUBLIC_SITE_URL` | Al compilar | `http://localhost:3000` | Origen público (`https://dominio`) para `sitemap.xml` y `robots.txt`. En el compose sale de `PUBLIC_ORIGIN` o `DOMAIN` |
| `NEXT_PUBLIC_ADSENSE_CLIENT` | Al compilar | vacío | ID de cliente de Google AdSense (`ca-pub-…`). Vacío o inválido: no se carga ningún script de Google, no hay bloques de anuncios ni `ads.txt` (404) y la CSP no cambia |
| `NEXT_PUBLIC_ADSENSE_SLOT_COMPENDIUM` | Al compilar | vacío | ID del bloque de anuncios del compendio (listas y fichas de conjuros, dotes y reglas) |
| `NEXT_PUBLIC_ADSENSE_SLOT_TOOLS` | Al compilar | vacío | ID del bloque de las herramientas sin campaña (iniciativa y tiradas) |

El front no tiene secretos: todo lo sensible lo maneja el backend. Los IDs de AdSense son públicos (aparecen en el HTML).

## Compose de producción (`deploy/.env.production`)

Además de las del backend:

| Variable | Oblig. | S | Por defecto | Qué hace |
|---|---|---|---|---|
| `DOMAIN` | Sí | | — | Dominio público. Caddy pide el certificado para él y arma `CORS_ALLOWED_ORIGINS=https://<DOMAIN>` |
| `ACME_EMAIL` | Sí | | — | Email para los avisos de Let's Encrypt |
| `MYSQL_ROOT_PASSWORD` | Sí | **S** | — | Contraseña de `root` de MySQL (la usan `backup.sh` y `restore.sh` dentro del contenedor) |
| `MYSQL_DATABASE` | | | `goblinmaster` | Nombre de la base |
| `PUBLIC_ORIGIN` | | | `https://<DOMAIN>` | Solo si Caddy no usa el 443 (pruebas locales) |
| `HTTP_PORT`, `HTTPS_PORT` | | | `80`, `443` | Puertos que publica Caddy |
| `APP_VERSION` | | | `latest` | Etiqueta de las imágenes; permite volver a una anterior |
| `COMPOSE_PROJECT_NAME` | | | `goblinmaster` | Nombre del proyecto (prefijo de contenedores y volúmenes) |
| `BACKUP_RETENTION_DAYS` | | | `14` | Días que `backup.sh` guarda las copias (base e imágenes) |
| `IMAGES_MEM_LIMIT` | | | `512m` | Tope de memoria del contenedor de imágenes (pico medido: 207 MB) |
| `RATE_LIMIT_MEDIA_PER_MINUTE` | | | `600` | Pedidos a `/media` por IP y minuto en el servicio de imágenes |
| `IMAGE_LOG_LEVEL` | | | `info` | Nivel de log del servicio de imágenes (`LOG_LEVEL`) |
| `ADSENSE_CLIENT`, `ADSENSE_SLOT_COMPENDIUM`, `ADSENSE_SLOT_TOOLS` | | | vacío | Pasan a las `NEXT_PUBLIC_ADSENSE_*` del build del front. Al cambiarlos hay que recompilar la imagen `web` |

## Pruebas

Los tests no usan ninguna de estas variables con valores reales: el perfil `test` (`src/test/resources/application-test.properties`) define secretos de prueba y Testcontainers levanta su propia base. Los E2E usan la base `gm_test` (ver `globinMasterFront/docs/testing.md`).
