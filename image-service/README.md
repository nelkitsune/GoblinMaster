# Servicio de imágenes de Goblin Master

🇬🇧 [English version](README.en.md)

Microservicio en Node.js que recibe las imágenes de Goblin Master (avatares, portadas de campaña y personajes): las valida, las convierte a WebP en tres tamaños, las guarda en disco y las entrega al navegador. Reemplaza a Cloudinary.

**Stack:** Node.js 24, TypeScript estricto, Fastify 5, sharp (libvips), Vitest.

## Cómo encaja

```mermaid
flowchart LR
  B[Navegador] -- "GET /media/*" --> P[Proxy<br/>Next en desarrollo · Caddy en producción]
  P --> S[image-service :3100]
  B -- "/api/*" --> N[Next] --> A[Spring Boot]
  A -- "PUT/GET/DELETE /internal/*<br/>Authorization: Bearer" --> S
  A --> D[(MySQL<br/>referencias y metadatos)]
  S --> V[(Volumen<br/>/data/images)]
```

- **Spring decide los permisos.** Verifica quién es el usuario y si puede cambiar la imagen, y recién entonces llama al servicio. El servicio no conoce usuarios ni campañas.
- **El servicio valida y procesa.** No confía en el navegador ni en Spring: revisa cada archivo desde cero.
- **MySQL guarda solo referencias**, nunca los archivos.

## Qué hace con cada archivo

1. **Valida** sin decodificar: tamaño (5 MB), firma binaria (solo JPEG, PNG y WebP), formato real según sharp, dimensiones (16 a 8000 px, hasta 40 MP, proporción de hasta 10:1) y que no sea animado. **SVG, HTML, XML, PDF, ZIP, GIF y ejecutables se rechazan siempre**, por contenido: no importan la extensión ni el `Content-Type` del cliente.
2. **Procesa** con sharp: aplica la orientación EXIF, descarta todos los metadatos (EXIF, GPS, XMP, ICC), conserva la transparencia y genera tres variantes WebP sin deformar ni agrandar:

   | Variante | Caja máxima | Calidad | Uso |
   |---|---|---|---|
   | `thumb` | 300 × 300 | 75 | Listados y avatares chicos |
   | `standard` | 1200 × 1200 | 80 | Fichas y perfiles |
   | `large` | 1920 × 1920 | 80 | Portadas y retratos en pantalla grande |

   La caja de `large` es cuadrada: limita el lado mayor, así un retrato nunca queda más chico que su `standard`. Si la imagen entra entera en la caja de `standard`, `large` saldría idéntica: no se guarda un segundo archivo (`"sameAs": "standard"` en los metadatos) y `/media/…/large` entrega el de `standard`. Las calidades salen de la medición de [`docs/arquitectura.md`](../docs/arquitectura.md#64-variantes-y-medición).

3. **Guarda** de forma atómica en `{STORAGE_DIR}/{categoría}/{uuid}/`. El nombre es el UUID que genera Spring; nunca el nombre original.
4. **Entrega** por `GET /media/{categoría}/{uuid}/{variante}`. Las imágenes de personajes son privadas: solo se sirven con una **URL firmada** vigente que arma Spring.

## API

La documentación completa está en [`openapi.json`](openapi.json) (`npm run openapi` la regenera) y en `GET /internal/openapi.json`, con token.

| Método | Ruta | Quién | Qué hace |
|---|---|---|---|
| `PUT` | `/internal/images/{category}/{id}?visibility=public\|signed` | Spring | Sube el archivo crudo (`application/octet-stream`). 201 nueva; 200 si ya existe con el mismo archivo (idempotente); 409 con otro archivo |
| `GET` | `/internal/images/{category}/{id}` | Spring | Metadatos: dimensiones, tamaños, variantes y fecha |
| `DELETE` | `/internal/images/{category}/{id}` | Spring | Borra todas las variantes. 204, o 404 si no existía |
| `GET` | `/internal/images/{category}?olderThan=&limit=` | Spring | Imágenes creadas antes de una fecha, para buscar huérfanas |
| `GET`/`HEAD` | `/media/{category}/{id}/{variant}[?exp&kid&sig]` | Navegador | La variante en WebP. Cualquier error, 404 |
| `GET` | `/health` | Orquestador | `{"status":"ok"}` |

**Categorías:** `users`, `campaigns`, `characters` (PJ y PNJ) y `misc`.

**Errores:** `{"error":{"code":"unsupported_format","message":"…"}}`. Spring traduce el `code`. Los códigos son `unauthorized` (401), `not_found` (404), `invalid_request` (400), `file_empty` (400), `unsupported_media_type` y `unsupported_format` (415), `file_too_large` (413), `invalid_dimensions` y `corrupt_image` (422), `conflict` (409), `rate_limited` (429), `busy` y `timeout` (503) e `internal` (500).

Ejemplo de respuesta de una subida:

```json
{
  "id": "0f8fad5b-d9cb-469f-a165-70867728950e",
  "category": "campaigns",
  "visibility": "public",
  "format": "webp",
  "width": 1920,
  "height": 1280,
  "hasAlpha": false,
  "originalBytes": 1843200,
  "storedBytes": 214530,
  "variants": {
    "thumb": { "path": "/media/campaigns/0f8f…/thumb", "width": 300, "height": 200, "bytes": 12040 },
    "standard": { "path": "/media/campaigns/0f8f…/standard", "width": 1200, "height": 800, "bytes": 88210 },
    "large": { "path": "/media/campaigns/0f8f…/large", "width": 1920, "height": 1280, "bytes": 114280 }
  },
  "createdAt": "2026-12-12T13:53:00.000Z",
  "processing": { "processingMs": 412, "reductionPct": 95.2 }
}
```

`reductionPct` compara la variante `standard` con el archivo recibido. `storedBytes` es lo que ocupa en disco: una variante con `sameAs` no suma. Los números del ejemplo son ilustrativos.

## Seguridad

| Tema | Cómo |
|---|---|
| Entre servicios | `Authorization: Bearer` con `IMAGE_SERVICE_TOKEN` (32+ caracteres), comparado en tiempo constante. Durante una rotación también vale `IMAGE_SERVICE_TOKEN_PREVIOUS`. En producción el servicio no tiene puerto publicado y el proxy solo enruta `GET/HEAD /media/*` |
| Imágenes privadas | `?exp=&kid=&sig=`, con `sig = HMAC-SHA256("{category}/{id}:{exp}")` en base64url. Vencen como máximo a las 48 h (`MAX_SIGNED_TTL_SECONDS`). La visibilidad sale de lo guardado, no de la URL. Para rotar se agrega otra clave a `IMAGE_URL_SIGNING_KEYS` |
| Archivos | Firma binaria + formato de sharp tienen que coincidir. Se re-codifica siempre: nunca se sirve el archivo recibido |
| Recursos | `limitInputPixels`, dimensiones leídas de la cabecera antes de decodificar, `MAX_CONCURRENT_JOBS` y `MAX_QUEUED_JOBS` (cola llena → 503), timeout por imagen, sin caché de libvips, límite por IP (429) |
| Rutas | Solo categorías de una lista y UUID v4; cada ruta se comprueba contra la raíz. Ningún dato del cliente forma una ruta |
| Respuestas | `nosniff`, `Content-Security-Policy: default-src 'none'; sandbox`, `Cross-Origin-Resource-Policy: same-site`, `X-Robots-Tag: noindex` |
| Logs | JSON (pino), sin la query (la firma va ahí) ni el header `Authorization`. Cada subida registra formato, dimensiones, bytes antes y después, reducción y tiempo |
| Contenedor | Usuario `node`, código de solo lectura, solo `/data/images` escribible (0700; archivos 0600) |

## Variables de entorno

Todas están en [`.env.example`](.env.example), con su explicación. Obligatorias: `IMAGE_SERVICE_TOKEN` e `IMAGE_URL_SIGNING_KEYS`. El servicio no arranca con un secreto de menos de 32 caracteres ni con un valor fuera de rango.

## Desarrollo

```bash
cp .env.example .env     # y completá los dos secretos
npm install
npm run dev              # http://127.0.0.1:3100, recarga al guardar
npm run lint && npm run typecheck && npm test
npm run test:coverage
npm run build && npm start
```

## Docker

```bash
docker build -t goblinmaster-images .
docker run -d --name gm_images \
  -e IMAGE_SERVICE_TOKEN=… -e IMAGE_URL_SIGNING_KEYS=k1:… \
  -v gm_images_data:/data/images \
  --read-only --tmpfs /tmp --cap-drop ALL --security-opt no-new-privileges --memory 512m \
  goblinmaster-images
```

**Las imágenes viven en el volumen `/data/images`.** Sin un volumen persistente se pierden al recrear el contenedor. Si el hosting no da disco persistente, hay que implementar `ImageStore` sobre un almacenamiento de objetos (`src/storage/imageStore.ts`); la API y Spring no cambian.

## Estructura

```
src/
  app.ts                 armado de Fastify: plugins, cabeceras, errores
  server.ts              arranque y cierre ordenado
  config/env.ts          variables de entorno, validadas
  security/              token de servicio y URL firmadas
  validators/            firma binaria, formato real y dimensiones
  processors/            variantes WebP con sharp
  services/              casos de uso e idempotencia; límite de trabajos
  storage/               interfaz ImageStore y LocalDiskStore
  routes/                /internal (Spring) y /media (navegador)
tests/                   Vitest; los archivos de prueba se generan con sharp
```

La matriz de pruebas está en `../docs/testing.md`, sección 2.10.
