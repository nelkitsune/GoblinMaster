/**
 * Entrega de imágenes al navegador: `GET /media/{category}/{id}/{variant}`.
 *
 * - Las imágenes `public` (avatares y portadas) se sirven a cualquiera con la URL; el id es un
 *   UUID v4, no se puede adivinar ni listar.
 * - Las `signed` (personajes) exigen una firma vigente (`exp`, `kid`, `sig`) que arma Spring
 *   solo para quien puede verlas. La visibilidad sale de lo guardado, no de la URL.
 * - Cualquier problema (id mal formado, variante inexistente, firma ausente, vencida o
 *   alterada, imagen borrada) responde el mismo 404: no se confirma qué existe.
 * - Solo se sirven los WebP que generó el servicio, con `nosniff` y una CSP que no deja
 *   ejecutar nada aunque se abran directo.
 */
import type { FastifyPluginAsync } from "fastify";
import type { Config } from "../config/env.js";
import { AppError } from "../errors.js";
import { createSignatureVerifier, type SignatureParams } from "../security/signedUrl.js";
import type { ImageStore } from "../storage/imageStore.js";
import { VARIANTS, CATEGORIES, isCategory, isImageId, isVariant } from "../types/images.js";

const PUBLIC_MAX_AGE = 24 * 3600;
const SIGNED_MAX_AGE = 24 * 3600;

interface Options {
  config: Config;
  store: ImageStore;
}

export const mediaRoutes: FastifyPluginAsync<Options> = async (app, { config, store }) => {
  const verify = createSignatureVerifier(config.signingKeys, config.maxSignedTtlSeconds);
  const notFound = () => new AppError("not_found", "Imagen inexistente");

  app.get<{ Params: { category: string; id: string; variant: string }; Querystring: SignatureParams }>(
    "/:category/:id/:variant",
    {
      config: { rateLimit: { max: config.rateLimit.mediaPerMinute, timeWindow: "1 minute" } },
      schema: {
        summary: "Obtener una variante",
        description:
          "Devuelve `image/webp`. Las imágenes privadas requieren `exp`, `kid` y `sig` (URL firmada por Spring). Cualquier error responde 404.",
        tags: ["media"],
        params: {
          type: "object",
          properties: {
            category: { type: "string", enum: [...CATEGORIES] },
            id: { type: "string", description: "UUID v4" },
            variant: { type: "string", enum: [...VARIANTS] },
          },
        },
        querystring: {
          type: "object",
          properties: {
            exp: { type: "string", description: "Vencimiento, en segundos desde 1970" },
            kid: { type: "string", description: "Clave usada para firmar" },
            sig: { type: "string", description: "HMAC-SHA256 en base64url" },
          },
        },
      },
      // Los parámetros se validan a mano: un valor inválido tiene que dar 404, no 400.
      attachValidation: true,
    },
    async (req, reply) => {
      const { category, id, variant } = req.params;
      if (!isCategory(category) || !isImageId(id) || !isVariant(variant)) throw notFound();

      const meta = await store.getMeta(category, id);
      if (!meta) throw notFound();

      let cacheControl = `public, max-age=${PUBLIC_MAX_AGE}`;
      if (meta.visibility === "signed") {
        if (!verify(category, id, req.query)) throw notFound();
        const secondsLeft = Number(req.query.exp) - Math.floor(Date.now() / 1000);
        cacheControl = `private, max-age=${Math.max(0, Math.min(SIGNED_MAX_AGE, secondsLeft))}`;
      }

      const etag = `"${id}-${variant}"`;
      reply.header("Cache-Control", cacheControl).header("ETag", etag).header("Vary", "Accept-Encoding");
      if (req.headers["if-none-match"] === etag) return reply.code(304).send();

      // Una variante idéntica a otra no tiene archivo propio: se entrega el de la otra.
      const sameAs = meta.variants[variant]?.sameAs;
      const source = sameAs && isVariant(sameAs) && !meta.variants[sameAs]?.sameAs ? sameAs : variant;
      const file = await store.openVariant(category, id, source);
      if (!file) throw notFound();
      return reply.type("image/webp").header("Content-Length", file.size).send(file.stream);
    },
  );
};
