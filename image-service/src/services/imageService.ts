/**
 * Casos de uso: guardar, consultar y borrar imágenes.
 *
 * La subida es idempotente por id: el id lo genera Spring antes de llamar, así un reintento
 * (por un timeout, por ejemplo) no duplica la imagen. Con el mismo id y el mismo archivo
 * devuelve la imagen que ya existe; con el mismo id y otro archivo, 409.
 */
import { createHash } from "node:crypto";
import type { Config } from "../config/env.js";
import { AppError } from "../errors.js";
import { processImage } from "../processors/imageProcessor.js";
import type { ImageStore } from "../storage/imageStore.js";
import { VARIANTS, type Category, type ImageMeta, type Variant, type Visibility } from "../types/images.js";
import { validateImage } from "../validators/imageValidator.js";
import { JobLimiter } from "./jobLimiter.js";

export interface StoreMetrics {
  processingMs: number;
  /** Reducción de la variante estándar (la que reemplaza al original) respecto del archivo recibido. */
  reductionPct: number;
}

export interface StoreResult {
  created: boolean;
  meta: ImageMeta;
  metrics?: StoreMetrics;
}

export class ImageService {
  private readonly limiter: JobLimiter;

  constructor(
    private readonly store: ImageStore,
    private readonly config: Config,
  ) {
    this.limiter = new JobLimiter(config.processing.maxConcurrentJobs, config.processing.maxQueuedJobs);
  }

  async save(category: Category, id: string, visibility: Visibility, buf: Buffer): Promise<StoreResult> {
    const sha = createHash("sha256").update(buf).digest("hex");
    const existing = await this.store.getMeta(category, id);
    if (existing) return this.sameOrConflict(existing, sha);

    const validated = await validateImage(buf, this.config.limits);
    const processed = await this.limiter.run(() => processImage(buf, this.config));

    const meta: ImageMeta = {
      id,
      category,
      visibility,
      format: "webp",
      inputFormat: validated.format,
      sourceSha256: sha,
      // Dimensiones de la imagen ya orientada (la variante más grande, sin agrandar).
      width: processed.variants.large.width,
      height: processed.variants.large.height,
      hasAlpha: validated.hasAlpha,
      originalBytes: buf.length,
      variants: Object.fromEntries(
        VARIANTS.map((v) => {
          const { width, height, bytes, sameAs } = processed.variants[v];
          return [v, sameAs ? { width, height, bytes, sameAs } : { width, height, bytes }];
        }),
      ) as ImageMeta["variants"],
      createdAt: new Date().toISOString(),
    };

    const data = Object.fromEntries(VARIANTS.map((v) => [v, processed.variants[v].data])) as Record<Variant, Buffer>;
    const created = await this.store.put(meta, data);
    if (!created) {
      // Otro pedido con el mismo id terminó primero.
      const winner = await this.store.getMeta(category, id);
      if (!winner) throw new AppError("internal", "La imagen no quedó guardada");
      return this.sameOrConflict(winner, sha);
    }

    const standard = meta.variants.standard.bytes;
    return {
      created: true,
      meta,
      metrics: {
        processingMs: processed.processingMs,
        reductionPct: round1(((buf.length - standard) / buf.length) * 100),
      },
    };
  }

  async get(category: Category, id: string): Promise<ImageMeta> {
    const meta = await this.store.getMeta(category, id);
    if (!meta) throw new AppError("not_found", "Imagen inexistente");
    return meta;
  }

  async delete(category: Category, id: string): Promise<void> {
    if (!(await this.store.delete(category, id))) throw new AppError("not_found", "Imagen inexistente");
  }

  list(category: Category, olderThan: Date, limit: number) {
    return this.store.list(category, olderThan, limit);
  }

  private sameOrConflict(existing: ImageMeta, sha: string): StoreResult {
    if (existing.sourceSha256 !== sha) throw new AppError("conflict", "El id ya existe con otro archivo");
    return { created: false, meta: existing };
  }
}

const round1 = (n: number) => Math.round(n * 10) / 10;

/** Respuesta pública de una imagen: sin rutas del disco ni el hash del archivo. */
export function toImageResponse(meta: ImageMeta, metrics?: StoreMetrics) {
  // Lo que ocupa en disco: una variante que reutiliza otra no suma.
  const storedBytes = VARIANTS.reduce((sum, v) => sum + (meta.variants[v].sameAs ? 0 : meta.variants[v].bytes), 0);
  return {
    id: meta.id,
    category: meta.category,
    visibility: meta.visibility,
    format: meta.format,
    width: meta.width,
    height: meta.height,
    hasAlpha: meta.hasAlpha,
    originalBytes: meta.originalBytes,
    storedBytes,
    variants: Object.fromEntries(
      VARIANTS.map((v) => [v, { path: `/media/${meta.category}/${meta.id}/${v}`, ...meta.variants[v] }]),
    ),
    createdAt: meta.createdAt,
    ...(metrics ? { processing: metrics } : {}),
  };
}
