/**
 * Arma la aplicación Fastify. Separado de `server.ts` para que los tests la usen sin abrir
 * un puerto (`app.inject`).
 */
import rateLimit from "@fastify/rate-limit";
import swagger from "@fastify/swagger";
import Fastify, { type FastifyError, type FastifyInstance } from "fastify";
import fs from "node:fs/promises";
import sharp from "sharp";
import type { Config } from "./config/env.js";
import { AppError, errorBody } from "./errors.js";
import { internalRoutes } from "./routes/internalRoutes.js";
import { mediaRoutes } from "./routes/mediaRoutes.js";
import { ImageService } from "./services/imageService.js";
import type { ImageStore } from "./storage/imageStore.js";
import { LocalDiskStore } from "./storage/localDiskStore.js";

// Sin caché de libvips (memoria acotada y estable) y un hilo por imagen: la concurrencia la
// controla JobLimiter.
sharp.cache(false);
sharp.concurrency(1);

export interface BuildOptions {
  store?: ImageStore;
}

export async function buildApp(config: Config, options: BuildOptions = {}): Promise<FastifyInstance> {
  const app = Fastify({
    trustProxy: config.trustProxy,
    // Ningún pedido válido trae más que un archivo; el límite real de la subida va en su parser.
    bodyLimit: config.limits.maxUploadBytes,
    logger: {
      level: config.logLevel,
      redact: ["req.headers.authorization"],
      serializers: {
        // Sin la query: las URL firmadas llevan la firma ahí.
        req: (req) => ({ method: req.method, url: req.url.split("?")[0], ip: req.ip }),
      },
    },
  });

  const store = options.store ?? new LocalDiskStore(config.storageDir);
  await store.init();
  const images = new ImageService(store, config);

  await app.register(swagger, {
    openapi: {
      info: {
        title: "Goblin Master — servicio de imágenes",
        version: "1.0.0",
        description:
          "Valida, convierte a WebP, genera variantes (thumb 300×300, standard 1200×1200, large 1920×1920; WebP calidad 75, 80 y 80), guarda y sirve imágenes. Las rutas /internal las usa solo el backend de Spring.",
      },
      components: {
        securitySchemes: { serviceToken: { type: "http", scheme: "bearer", description: "IMAGE_SERVICE_TOKEN" } },
      },
      tags: [
        { name: "internal", description: "Solo para el backend (token de servicio)" },
        { name: "media", description: "Entrega al navegador" },
      ],
    },
  });
  await app.register(rateLimit, {
    global: false,
    errorResponseBuilder: () => new AppError("rate_limited", "Demasiadas solicitudes"),
  });

  app.addHook("onSend", async (_req, reply) => {
    reply.header("X-Content-Type-Options", "nosniff");
    reply.header("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'; sandbox");
    reply.header("Cross-Origin-Resource-Policy", "same-site");
    reply.header("Referrer-Policy", "no-referrer");
    reply.header("X-Robots-Tag", "noindex, nofollow");
  });

  app.setErrorHandler((err: FastifyError | AppError, req, reply) => {
    if (err instanceof AppError) {
      if (err.status >= 500) req.log.error({ code: err.code }, err.message);
      else req.log.info({ code: err.code }, err.message);
      return reply.code(err.status).send(errorBody(err.code, err.message));
    }
    const mapped = mapFrameworkError(err);
    if (mapped) return reply.code(mapped.status).send(errorBody(mapped.code, mapped.message));
    req.log.error({ err }, "Error no previsto");
    return reply.code(500).send(errorBody("internal", "Error interno"));
  });

  app.setNotFoundHandler((_req, reply) => reply.code(404).send(errorBody("not_found", "Recurso inexistente")));

  await app.register(internalRoutes, { prefix: "/internal", config, images });
  await app.register(mediaRoutes, { prefix: "/media", config, store });

  app.get("/health", { schema: { hide: true } }, async (_req, reply) => {
    try {
      await fs.access(config.storageDir);
      return { status: "ok" };
    } catch {
      return reply.code(503).send({ status: "unavailable" });
    }
  });

  return app;
}

function mapFrameworkError(err: FastifyError): AppError | null {
  switch (err.code) {
    case "FST_ERR_CTP_BODY_TOO_LARGE":
      return new AppError("file_too_large", "Archivo demasiado grande");
    case "FST_ERR_CTP_INVALID_MEDIA_TYPE":
    case "FST_ERR_CTP_INVALID_CONTENT_LENGTH":
      return new AppError("unsupported_media_type", "Tipo de contenido no admitido");
    case "FST_ERR_CTP_EMPTY_JSON_BODY":
    case "FST_ERR_CTP_INVALID_JSON_BODY":
      return new AppError("invalid_request", "Cuerpo inválido");
  }
  if (err.validation) return new AppError("invalid_request", "Parámetros inválidos");
  if (err.statusCode === 413) return new AppError("file_too_large", "Archivo demasiado grande");
  if (err.statusCode === 415) return new AppError("unsupported_media_type", "Tipo de contenido no admitido");
  return null;
}
