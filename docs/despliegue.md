# Despliegue en producción

Guía de la Fase 8 de la auditoría (2026-12-05). Describe un despliegue de ejemplo en **un solo servidor** con Docker Compose. **Todavía no se desplegó nada**: todo lo de este documento se probó en local, con el resultado que se indica en la sección 12.

Antes de publicar hay que completar los documentos legales (`globinMasterFront/content/legal/es/`) y hacerlos revisar.

## 1. Arquitectura

```mermaid
flowchart LR
    U[Navegador] -- HTTPS 443 --> C[Caddy<br/>certificado automático]
    C -- HTTP, red interna --> W[web<br/>Next.js standalone]
    C -- /media --> I[images<br/>image-service]
    W -- /api y /auth --> A[api<br/>Spring Boot, perfil prod]
    A -- TLS 1.3 --> D[(db<br/>MySQL 8.0)]
    A -- /internal, con token --> I
    I --> V[(volumen images_data)]
```

- **Solo Caddy publica puertos (80 y 443).** El backend, la base y el servicio de imágenes no son accesibles desde Internet. La base está en una red interna que solo ven el backend y el servicio de imágenes (que no la usa).
- **Imágenes:** Caddy pasa `/media/*` directo al servicio de imágenes, sin pasar por Next. Las rutas `/internal` del servicio no se publican: solo las usa el backend, con `IMAGE_SERVICE_TOKEN`. El contenedor corre con el sistema de archivos de solo lectura (salvo su volumen), sin *capabilities*, como usuario `node` y con 512 MB de memoria como tope (`IMAGES_MEM_LIMIT`). El diseño está en [`arquitectura.md`](arquitectura.md#6-imágenes).
- **El navegador habla solo con el front.** Next reenvía `/api/*` y `/auth/*` al backend, así que las cookies son de primera parte.
- **MySQL exige conexiones cifradas** (`--require-secure-transport=ON`). El backend se conecta con `sslMode=REQUIRED`.
- **Caddy reemplaza el `X-Forwarded-For` que manda el cliente por su IP real.** Por eso el límite de intentos del backend no se puede engañar con una cabecera falsa (verificado, ver la sección 12).

Archivos (en `GoblinMaster/`):

| Archivo | Qué es |
|---|---|
| `Dockerfile` | Imagen del backend: compila con JDK 21 y corre con JRE 21, usuario sin privilegios |
| `../globinMasterFront/Dockerfile` | Imagen del front: Next en modo standalone, usuario `node` |
| `image-service/Dockerfile` | Imagen del servicio de imágenes: Node 24, usuario `node`, código de solo lectura |
| `deploy/docker-compose.prod.yml` | Los cinco servicios, con chequeos de salud y tope de logs |
| `deploy/caddy/` | Imagen de Caddy con su `Caddyfile` |
| `deploy/.env.production.example` | Variables a completar (ver [`variables-entorno.md`](variables-entorno.md)) |
| `deploy/backup.sh`, `deploy/restore.sh` | Copias de seguridad y restauración |
| `src/main/resources/application-prod.properties` | Perfil `prod` del backend |

## 2. Requisitos del servidor

- **Sistema y Docker:** Linux con Docker Engine y Docker Compose v2.
- **Memoria:** 2 GB de RAM como mínimo. MySQL y la JVM son lo que más usa; se puede limitar la JVM con `JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=60`. El servicio de imágenes usa unos 90 MB en reposo y llegó a 207 MB procesando con la cola llena (tope del contenedor: 512 MB).
- **Disco:** además de la base y las copias, el volumen de imágenes. En la medición, cada imagen ocupó entre 9 y 608 KB con sus variantes (ver [`arquitectura.md`](arquitectura.md#64-variantes-y-medición)).
- **Puertos y DNS:** los puertos 80 y 443 libres y abiertos en el firewall, y un dominio con un registro DNS **A** (y **AAAA** si hay IPv6) que apunte al servidor.
- **Repositorios:** los dos, uno al lado del otro:

  ```
  /srv/goblinmaster/
  ├── GoblinMaster/
  └── globinMasterFront/
  ```

**Seguridad del servidor (recomendado):**
- firewall con solo 22, 80 y 443 abiertos;
- acceso por SSH con clave, sin contraseña ni `root`;
- actualizaciones automáticas de seguridad del sistema.

## 3. Primer despliegue

```bash
cd /srv/goblinmaster/GoblinMaster/deploy
cp .env.production.example .env.production
chmod 600 .env.production
# Completar .env.production. Para los secretos:
openssl rand -base64 48   # JWT_SECRET
openssl rand -base64 24   # MYSQL_ROOT_PASSWORD y DB_PASSWORD (uno distinto cada vez)
openssl rand -base64 48   # IMAGE_SERVICE_TOKEN
openssl rand -base64 48   # el secreto de IMAGE_URL_SIGNING_KEYS, como k1:<secreto>

# Compilar y levantar. La primera vez tarda varios minutos.
docker compose -f docker-compose.prod.yml --env-file .env.production up -d --build

# Cargar el contenido oficial (conjuros, dotes, reglas). La base arranca vacía.
# Corre aparte y termina solo (~20 s). Se puede repetir: no duplica nada.
docker compose -f docker-compose.prod.yml --env-file .env.production \
  run --rm --no-deps api --import-official --exit-after-import
```

**Primer administrador:**
1. Registrate desde el sitio.
2. Promové tu usuario en la base:

   ```bash
   docker compose -f docker-compose.prod.yml --env-file .env.production exec db \
     sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot goblinmaster \
       -e "UPDATE users SET role = '"'"'ADMIN'"'"' WHERE email = '"'"'tu-email@dominio'"'"'"'
   ```

3. Cerrá sesión y volvé a entrar.

**Comprobación después del despliegue:**

| Comprobación | Esperado |
|---|---|
| `docker compose ... ps` | Los cinco servicios `Up` y `healthy` (Caddy no tiene chequeo propio) |
| `https://<dominio>/` | 200, con candado válido |
| `http://<dominio>/` | Redirige a `https://` (308) |
| `https://<dominio>/conjuros`, buscar "bola" | Resultados |
| Registro e inicio de sesión | Funciona; las cookies tienen `Secure` |
| `https://<dominio>/actuator/health` | 404: el chequeo de salud no es público |
| Subir un avatar desde el perfil | Se ve; su URL empieza con `/media/users/` |
| `https://<dominio>/internal/images/users` | 404: las rutas internas del servicio no son públicas |

**Una base con imágenes en Cloudinary** (de antes de V60) no puede pasar directo a esta versión: V62 se niega a borrar las columnas viejas si queda alguna entidad sin migrar. Ver [`arquitectura.md`](arquitectura.md#65-retiro-de-cloudinary).

## 4. HTTPS

Caddy pide el certificado a Let's Encrypt la primera vez y lo renueva solo. Los certificados se guardan en el volumen `caddy_data`: **no lo borres**, porque Let's Encrypt limita cuántos certificados se pueden pedir por semana.

- **`ACME_EMAIL`** es obligatorio: ahí llegan los avisos si una renovación falla.
- **HSTS:** el front manda `Strict-Transport-Security` por un año con `includeSubDomains`. Una vez publicado, los navegadores no van a aceptar ese dominio ni sus subdominios por HTTP. Asegurate de que todos los subdominios tengan HTTPS antes de publicar.
- **Prueba local:** con `DOMAIN=localhost`, Caddy usa su CA interna (certificado de prueba). Así se probó en la sección 12, con `HTTPS_PORT=8443` y `PUBLIC_ORIGIN=https://localhost:8443`.

## 5. Secretos

- `.env.production` **no se versiona** (`deploy/.gitignore`) y queda con permisos `600`. Las imágenes no incluyen secretos: los `.dockerignore` excluyen `.env*` y `deploy/`.
- **`JWT_SECRET`:** cambiarlo invalida todas las sesiones (todos tienen que volver a entrar). Hacerlo si se sospecha una filtración.
- **`IMAGE_SERVICE_TOKEN`:** lo comparten el backend y el servicio de imágenes; cambiarlo exige reiniciar los dos.
- **`IMAGE_URL_SIGNING_KEYS`:** para rotar sin cortar las URL de personajes ya entregadas, agregá la clave nueva adelante (`k2:<nuevo>,k1:<viejo>`) y sacá la vieja después de 24 h, cuando ya vencieron las firmadas con ella.
- Usá valores **nuevos** en producción, nunca los de desarrollo.
- **Copias de seguridad:** contienen datos personales. Guardalas cifradas y con acceso restringido (ver la sección 9).

## 6. Migraciones de la base

Flyway aplica las migraciones pendientes **al arrancar el backend**. Hibernate valida el esquema (`ddl-auto=validate`): si algo no coincide, el backend no arranca y el sitio sigue con la versión anterior hasta que se corrija.

- Antes de actualizar, hacé una copia (`./backup.sh`).
- Nunca se edita una migración ya aplicada. Los cambios van en una nueva `V<n+1>__…`.
- Las migraciones solo van hacia adelante: para volver atrás hay que restaurar una copia (ver la sección 8).

## 7. Actualizar

```bash
cd /srv/goblinmaster/GoblinMaster/deploy
./backup.sh                                     # 1. copia antes de tocar nada
(cd ../ && git pull) && (cd ../../globinMasterFront && git pull)   # 2. código nuevo
# 3. compilar con una etiqueta nueva (por ejemplo, la fecha) y reemplazar los contenedores
APP_VERSION=2026-12-20 docker compose -f docker-compose.prod.yml --env-file .env.production up -d --build
docker compose -f docker-compose.prod.yml --env-file .env.production ps
```

Al recrear los contenedores el sitio queda unos segundos sin responder. El backend termina las peticiones en curso antes de cerrar (`server.shutdown=graceful`). Anotá cada `APP_VERSION` usada: es lo que permite volver atrás.

Si se actualizaron los documentos legales, cambiá también `LEGAL_TERMS_VERSION` para que coincida con la fecha de los documentos.

## 8. Volver a una versión anterior (rollback)

1. **Si la versión nueva no agregó migraciones**, alcanza con levantar las imágenes anteriores, que siguen guardadas localmente:

   ```bash
   APP_VERSION=2026-12-05 docker compose -f docker-compose.prod.yml --env-file .env.production up -d --no-build
   ```

2. **Si agregó migraciones**, el código viejo puede no funcionar con el esquema nuevo: Hibernate lo detecta y el backend no arranca. En ese caso:
   - restaurá la copia hecha antes de actualizar (`./restore.sh backups/<archivo> --yes`);
   - levantá la versión anterior como en el paso 1.

   Se pierden los datos cargados entre la copia y el rollback.

Las imágenes viejas ocupan disco. Borralas cuando ya no las necesites: `docker image rm goblinmaster-api:<versión>`.

## 9. Copias de seguridad

- **Crear una copia:** `deploy/backup.sh`, sin frenar el sitio, deja dos archivos con la misma marca de tiempo:
  - `goblinmaster-<fecha>.sql.gz`: la base, con `mysqldump --single-transaction`;
  - `images-<fecha>.tar.gz`: el volumen de imágenes, sin las escrituras y borrados en curso (`.tmp`, `.trash`).

  Copia primero la base y después las imágenes: así, una imagen subida entre las dos copias queda en el `tar` sin que la base la nombre (el barrido la borra), y no al revés. Comprueba que cada archivo esté completo (si no, lo descarta y termina con error) y borra los de más de `BACKUP_RETENTION_DAYS` días (14 por defecto).
- **Restaurar:** `deploy/restore.sh <base.sql.gz> [images.tar.gz] --yes`. Primero hace una copia del estado actual; después frena el backend, restaura la base y, si se pasó, reemplaza el contenido del volumen de imágenes (con el servicio frenado), y vuelve a levantar todo. Sin `--yes` no hace nada. Restaurá juntos los dos archivos de la misma fecha.
- **Controlar las imágenes después de restaurar:** `--check-images` revisa que cada imagen activa de la base exista en el servicio. Solo lee; con `--exit-after-check` termina con código 1 si falta alguna y lista las que faltan.

  ```bash
  docker compose -f docker-compose.prod.yml --env-file .env.production \
    run --rm api --check-images --exit-after-check
  ```

  Si falta alguna (por ejemplo, porque se restauró una copia de imágenes más vieja que la base), esa entidad muestra el reemplazo de siempre (inicial o ícono) hasta que se vuelva a subir.

**Programación diaria** (crontab del usuario que maneja Docker):

```
0 4 * * * cd /srv/goblinmaster/GoblinMaster/deploy && ./backup.sh >> backups/backup.log 2>&1
```

**Importante:**
- **Copia fuera del servidor.** Una copia que vive en el mismo disco no sirve si se pierde el servidor. Sincronizá `deploy/backups/` a otro lugar (almacenamiento de objetos, otro servidor), cifrada, por ejemplo con `restic` o `rclone` con cifrado.
- **Probar la restauración** cada tanto en un entorno aparte. Una copia que nunca se restauró no está probada.
- **Qué no se copia:** los certificados de Caddy, que se vuelven a pedir solos.
- **Retención y privacidad:** el plazo que elijas tiene que figurar en la política de privacidad (hoy dice `[COMPLETAR: plazo]`). Una baja de cuenta sigue en las copias hasta que vencen.

## 10. Monitoreo

- **Chequeos de salud de Docker:**
  - `db`: `mysqladmin ping`;
  - `api`: `/actuator/health/readiness` dentro de la red interna, que no es público;
  - `web`: `/legal`;
  - `images`: `/health`, dentro del contenedor.

  Con `restart: unless-stopped`, Docker vuelve a levantar un servicio que se cae. Para verlos: `docker compose ... ps`.
- **Monitoreo externo (recomendado):** un servicio de *uptime* que consulte `https://<dominio>/legal` cada pocos minutos y avise por email si falla. Es lo único que detecta que el servidor entero se cayó.
- **Qué vigilar:**
  - el espacio en disco (base, copias, volumen de imágenes);
  - las respuestas 503 del servicio de imágenes (`busy`): si se repiten, la cola de procesamiento queda chica (`MAX_CONCURRENT_JOBS`, `MAX_QUEUED_JOBS`);
  - el vencimiento del certificado (Caddy lo renueva, pero si falla avisa a `ACME_EMAIL`);
  - las respuestas 5xx en los logs de Caddy.

## 11. Logs

| Servicio | Formato | Qué hay |
|---|---|---|
| `api` | JSON (ECS) por la salida estándar | Arranque, migraciones, errores. No registra contraseñas, tokens ni el cuerpo de las peticiones |
| `caddy` | JSON por la salida estándar | Una línea por petición: IP, ruta, estado y duración |
| `images` | JSON (pino) por la salida estándar | Subidas, borrados y rechazos con su código. No registra tokens, firmas ni la query de `/media` |
| `web`, `db` | Texto | Arranque y errores |

```bash
docker compose -f docker-compose.prod.yml --env-file .env.production logs -f api
docker compose -f docker-compose.prod.yml --env-file .env.production logs --since 1h caddy
```

Docker guarda como máximo 5 archivos de 10 MB por servicio (`x-logging` en el compose). Los logs de Caddy tienen la IP de cada visitante, que es un dato personal: el plazo de conservación tiene que figurar en la política de privacidad (hoy `[COMPLETAR]`). Con el tope de tamaño, ese plazo depende del tráfico. Si necesitás un plazo fijo o búsquedas, mandá los JSON a un colector (Loki, Elastic, un servicio administrado).

## 12. Verificación en local (2026-12-05)

Se levantó el compose completo en Docker Desktop, como proyecto aparte (`gm_prodtest`, con volúmenes propios y sin tocar la base de desarrollo). Se usó `DOMAIN=localhost`, `HTTPS_PORT=8443` y el límite de registros en 3 por IP.

| Prueba | Resultado |
|---|---|
| Compilar las tres imágenes | ✅ api 581 MB, web 361 MB (la app ocupa 86 MB; el resto es Node) |
| Servicios sanos | ✅ `db`, `api` y `web` en `healthy`; Caddy con su certificado interno |
| Puertos publicados | ✅ Solo Caddy (8088 y 8443). `api` y `db` no publican nada |
| Migraciones | ✅ Flyway aplicó V1–V52 sobre la base vacía (50 registros por el hueco V18–V19) |
| TLS hacia MySQL | ✅ `require_secure_transport=ON`; la conexión del backend usa TLS 1.3 |
| Perfil y logs | ✅ Perfil `prod` activo; logs en JSON (ECS) |
| HTTPS y redirección | ✅ `/` responde 200; `http://` redirige con 308 a `https://` |
| Cabeceras | ✅ CSP con nonce, HSTS, `X-Frame-Options: DENY`; sin `X-Powered-By` |
| Chequeo de salud | ✅ `/actuator/health` no es accesible desde afuera (404) |
| Documentos legales | ✅ `/legal/terminos` responde 200; `/legal/no-existe`, 404 |
| Importación puntual | ✅ `run --rm api --import-official --exit-after-import` terminó con código 0 en 21 s: 1683 conjuros, 227 dotes y 151 reglas |
| Cookies | ✅ `gm_session`, `gm_auth` y `XSRF-TOKEN` con `Secure` y `SameSite=Lax`; `gm_session` con `HttpOnly` |
| CSRF | ✅ Una escritura sin `X-XSRF-TOKEN` da 403; con el token, 200 |
| `X-Forwarded-For` falso | ✅ Con una IP falsa distinta en cada intento, el cuarto registro dio 429: Caddy usa la IP real |
| `backup.sh` | ✅ Copia de 1,3 MB, comprobada |
| `restore.sh` | ✅ Sin `--yes`, no hace nada (código 2). Con `--yes`, después de borrar 2 usuarios, la base volvió a tener los 3 |
| Rotación | ✅ Borró la copia de hace 20 días y dejó un archivo que no es una copia |

**Problemas encontrados en la prueba, ya corregidos:**
- **`mvnw` con finales de línea CRLF:** si el repositorio se clonó en Windows, el build de la imagen fallaba. El Dockerfile los normaliza.
- **Docker Desktop no podía montar el `Caddyfile` desde el disco `D:`** ("the path … is not shared from the host"). Ahora el `Caddyfile` va dentro de una imagen propia de Caddy, así que no depende de las carpetas compartidas del host.
- **Con `ACME_EMAIL` vacío, Caddy no arrancaba:** ahora es obligatorio en el compose.
- **El importador no terminaba solo:** se agregó `--exit-after-import`.

### 12.1 Servicio de imágenes (2026-12-12)

Mismo procedimiento (`gm_prodtest`, `DOMAIN=localhost`, `HTTPS_PORT=8443`, secretos generados para la prueba), con el servicio de imágenes en el compose. Al terminar, `down -v`.

| Prueba | Resultado |
|---|---|
| Servicios sanos | ✅ `db`, `images`, `api` y `web` en `healthy`; `api` y Caddy esperan a `images` |
| Subidas por Caddy | ✅ Avatar, portada y retrato de personaje; las variantes responden 200 `image/webp` con `Cache-Control` de 1 día |
| Personaje | ✅ Con la URL firmada, 200; sin firma, 404 |
| Variante repetida | ✅ La portada de 1000 × 206 guarda dos archivos (`thumb`, `standard`); `large` entrega los mismos bytes con otro ETag |
| Rutas internas | ✅ `/internal/images/...` desde afuera da 404 |
| Cabeceras de `/media` | ✅ `nosniff`, `X-Robots-Tag: noindex`, CSP `default-src 'none'; sandbox` |
| Aislamiento | ✅ Escribir en `/app` falla (solo lectura); el volumen es escribible; usuario `node`, sin *capabilities*; sin puertos publicados; 56 MB en uso de 512 |
| Reemplazo | ✅ Al cambiar el avatar, la URL anterior pasa a 404 |
| `backup.sh` | ✅ Base (12 KB) e imágenes (252 KB, tres imágenes); si el `tar` falla, descarta el archivo y termina con error |
| `restore.sh` | ✅ Sin `--yes`, código 2. Con la base y las imágenes de antes del reemplazo, volvió el avatar original (200) |
| `--check-images` | ✅ Código 0 con las 3 presentes; después de borrar una carpeta del volumen, código 1 y la lista de la faltante |

## 13. Límites conocidos

- **Una sola instancia.** El límite de intentos guarda los contadores en memoria: se reinicia con el backend y no se comparte entre réplicas. Para escalar horizontalmente hay que llevarlo a Redis.
- **Un solo servidor.** No hay alta disponibilidad: si el servidor cae, el sitio cae. Mitigación: copias fuera del servidor y un procedimiento probado para levantar todo en otro.
- **Actualizar corta el servicio** unos segundos.
- **Flyway 11.7** avisa que soporta MySQL hasta 8.1. Funciona con 8.0, que es la versión del compose.
- **Imágenes en un volumen local:** no se comparten entre servidores ni tienen CDN. Para varios servidores haría falta un almacenamiento compartido; para tráfico alto, una CDN delante de `/media` (las públicas ya mandan `Cache-Control` de un día).
