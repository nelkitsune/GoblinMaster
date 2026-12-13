/**
 * API interna, solo para Spring: subir, consultar, borrar y listar. Todas las rutas exigen el
 * token de servicio. En producción, además, el servicio no tiene puerto publicado y el proxy
 * público solo enruta `GET/HEAD /media/*`: estas rutas no se alcanzan desde internet.
 *
 * El servicio no sabe de usuarios ni de permisos: Spring autoriza antes de llamar.
 */
import type { FastifyPluginAsync } from "fastify";
import type { Config } from "../config/env.js";
import { AppError } from "../errors.js";
import { createServiceAuthenticator } from "../security/serviceAuth.js";
import { toImageResponse, type ImageService } from "../services/imageService.js";
import { CATEGORIES, VARIANTS, VISIBILITIES, type Category, type Visibility } from "../types/images.js";

const UUID_V4_PATTERN = "^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$";

const errorSchema = {
  type: "object",
  properties: {
    error: {
      type: "object",
      properties: { code: { type: "string" }, message: { type: "string" } },
    },
  },
} as const;

const imageParams = {
  type: "object",
  required: ["category", "id"],
  properties: {
    category: { type: "string", enum: [...CATEGORIES] },
    id: { type: "string", pattern: UUID_V4_PATTERN, description: "UUID v4 que genera Spring" },
  },
  additionalProperties: false,
} as const;

const variantSchema = {
  type: "object",
  properties: {
    path: { type: "string" },
    width: { type: "integer" },
    height: { type: "integer" },
    bytes: { type: "integer" },
    sameAs: { type: "string", enum: [...VARIANTS] },
  },
} as const;

const imageSchema = {
  type: "object",
  properties: {
    id: { type: "string" },
    category: { type: "string", enum: [...CATEGORIES] },
    visibility: { type: "string", enum: [...VISIBILITIES] },
    format: { type: "string", enum: ["webp"] },
    width: { type: "integer" },
    height: { type: "integer" },
    hasAlpha: { type: "boolean" },
    originalBytes: { type: "integer" },
    storedBytes: { type: "integer" },
    variants: {
      type: "object",
      properties: { thumb: variantSchema, standard: variantSchema, large: variantSchema },
    },
    createdAt: { type: "string", format: "date-time" },
    processing: {
      type: "object",
      properties: { processingMs: { type: "integer" }, reductionPct: { type: "number" } },
    },
  },
} as const;

interface Options {
  config: Config;
  images: ImageService;
}

export const internalRoutes: FastifyPluginAsync<Options> = async (app, { config, images }) => {
  const isAuthorized = createServiceAuthenticator(config.serviceTokens);
  const rateLimit = { max: config.rateLimit.internalPerMinute, timeWindow: "1 minute" };

  app.addHook("onRequest", async (req) => {
    if (!isAuthorized(req.headers.authorization)) throw new AppError("unauthorized", "Token de servicio inválido");
  });

  // El archivo llega crudo (application/octet-stream), con el límite de tamaño aplicado
  // mientras se recibe: un cuerpo más grande se corta sin guardarlo entero en memoria.
  app.addContentTypeParser(
    "application/octet-stream",
    { parseAs: "buffer", bodyLimit: config.limits.maxUploadBytes },
    (_req, body, done) => done(null, body),
  );

  app.put<{ Params: { category: Category; id: string }; Querystring: { visibility?: Visibility } }>(
    "/images/:category/:id",
    {
      config: { rateLimit },
      schema: {
        summary: "Subir una imagen",
        description:
          "Cuerpo: el archivo crudo (`Content-Type: application/octet-stream`). Valida, genera las variantes WebP y guarda. Idempotente por id: el mismo archivo devuelve 200 con la imagen existente; otro archivo con el mismo id, 409.",
        tags: ["internal"],
        security: [{ serviceToken: [] }],
        params: imageParams,
        querystring: {
          type: "object",
          properties: { visibility: { type: "string", enum: [...VISIBILITIES], default: "public" } },
          additionalProperties: false,
        },
        response: {
          200: imageSchema,
          201: imageSchema,
          400: errorSchema,
          401: errorSchema,
          409: errorSchema,
          413: errorSchema,
          415: errorSchema,
          422: errorSchema,
          503: errorSchema,
        },
      },
    },
    async (req, reply) => {
      if (!Buffer.isBuffer(req.body)) {
        throw new AppError("unsupported_media_type", "El archivo tiene que llegar como application/octet-stream");
      }
      const { category, id } = req.params;
      const result = await images.save(category, id, req.query.visibility ?? "public", req.body);
      if (result.metrics) {
        req.log.info(
          {
            image: {
              category,
              inputFormat: result.meta.inputFormat,
              width: result.meta.width,
              height: result.meta.height,
              originalBytes: result.meta.originalBytes,
              standardBytes: result.meta.variants.standard.bytes,
              ...result.metrics,
            },
          },
          "Imagen procesada",
        );
      }
      return reply.code(result.created ? 201 : 200).send(toImageResponse(result.meta, result.metrics));
    },
  );

  app.get<{ Params: { category: Category; id: string } }>(
    "/images/:category/:id",
    {
      config: { rateLimit },
      schema: {
        summary: "Metadatos de una imagen",
        tags: ["internal"],
        security: [{ serviceToken: [] }],
        params: imageParams,
        response: { 200: imageSchema, 401: errorSchema, 404: errorSchema },
      },
    },
    async (req) => toImageResponse(await images.get(req.params.category, req.params.id)),
  );

  app.delete<{ Params: { category: Category; id: string } }>(
    "/images/:category/:id",
    {
      config: { rateLimit },
      schema: {
        summary: "Borrar una imagen y sus variantes",
        description: "Spring comprueba antes que ninguna entidad la use. 404 si no existía (para Spring, ya está borrada).",
        tags: ["internal"],
        security: [{ serviceToken: [] }],
        params: imageParams,
        response: { 204: { type: "null" }, 401: errorSchema, 404: errorSchema },
      },
    },
    async (req, reply) => {
      await images.delete(req.params.category, req.params.id);
      req.log.info({ image: { category: req.params.category } }, "Imagen borrada");
      return reply.code(204).send();
    },
  );

  app.get<{ Params: { category: Category }; Querystring: { olderThan: string; limit?: number } }>(
    "/images/:category",
    {
      config: { rateLimit },
      schema: {
        summary: "Listar imágenes creadas antes de una fecha",
        description: "Para buscar huérfanas: Spring compara con su tabla `images` y borra las que no conoce.",
        tags: ["internal"],
        security: [{ serviceToken: [] }],
        params: {
          type: "object",
          required: ["category"],
          properties: { category: { type: "string", enum: [...CATEGORIES] } },
          additionalProperties: false,
        },
        querystring: {
          type: "object",
          required: ["olderThan"],
          properties: {
            olderThan: { type: "string", format: "date-time" },
            limit: { type: "integer", minimum: 1, maximum: 1000, default: 500 },
          },
          additionalProperties: false,
        },
        response: {
          200: {
            type: "object",
            properties: {
              items: {
                type: "array",
                items: { type: "object", properties: { id: { type: "string" }, createdAt: { type: "string" } } },
              },
            },
          },
          401: errorSchema,
        },
      },
    },
    async (req) => ({
      items: await images.list(req.params.category, new Date(req.query.olderThan), req.query.limit ?? 500),
    }),
  );

  app.get("/openapi.json", { schema: { hide: true }, config: { rateLimit } }, async () => app.swagger());
};
