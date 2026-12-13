/**
 * Genera las variantes WebP de una imagen ya validada.
 *
 * - `.rotate()` sin argumentos aplica la orientación EXIF y la descarta.
 * - No se llama a `withMetadata`/`keepMetadata`: la salida no lleva EXIF, GPS, XMP ni ICC
 *   (sharp convierte a sRGB).
 * - `fit: inside` + `withoutEnlargement`: nunca deforma ni agranda. Una imagen vertical queda
 *   limitada por el alto y una horizontal por el ancho, siempre con su proporción.
 * - La transparencia se conserva: no se aplana contra un fondo y el canal alfa va sin pérdida.
 * - Si la imagen entra entera en la caja de standard y large tiene la misma calidad, large
 *   saldría idéntica: no se codifica dos veces y queda marcada `sameAs: "standard"`.
 * - `limitInputPixels` y `timeout` acotan la memoria y el tiempo, aunque la validación ya
 *   controló las dimensiones.
 */
import sharp from "sharp";
import type { Config } from "../config/env.js";
import { AppError } from "../errors.js";
import type { Variant, VariantInfo } from "../types/images.js";

export interface ProcessedVariant extends VariantInfo {
  data: Buffer;
}

export interface ProcessedImage {
  variants: Record<Variant, ProcessedVariant>;
  processingMs: number;
}

export async function processImage(buf: Buffer, config: Config): Promise<ProcessedImage> {
  const started = performance.now();
  const base = sharp(buf, {
    failOn: "error",
    limitInputPixels: config.limits.maxMegapixels * 1_000_000,
    sequentialRead: true,
  })
    .rotate()
    .timeout({ seconds: config.processing.jobTimeoutSeconds });

  const encode = async (variant: Variant): Promise<ProcessedVariant> => {
    const spec = config.variants[variant];
    const { data, info } = await base
      .clone()
      .resize({ width: spec.maxWidth, height: spec.maxHeight, fit: "inside", withoutEnlargement: true })
      .webp({ quality: spec.quality, alphaQuality: 100, effort: 4, smartSubsample: true })
      .toBuffer({ resolveWithObject: true });
    return { data, width: info.width, height: info.height, bytes: info.size };
  };

  try {
    const reuseLarge = largeEqualsStandard(await orientedSize(buf), config);
    const [thumb, standard, large] = await Promise.all([
      encode("thumb"),
      encode("standard"),
      reuseLarge ? Promise.resolve(null) : encode("large"),
    ]);
    return {
      variants: { thumb, standard, large: large ?? { ...standard, sameAs: "standard" } },
      processingMs: Math.round(performance.now() - started),
    };
  } catch (e) {
    const msg = e instanceof Error ? e.message : "";
    if (/timeout/i.test(msg)) throw new AppError("timeout", "El procesamiento superó el tiempo máximo");
    throw new AppError("corrupt_image", "No se pudo decodificar la imagen");
  }
}

/** Ancho y alto ya aplicada la orientación EXIF (5 a 8 giran 90°). */
async function orientedSize(buf: Buffer): Promise<{ width: number; height: number }> {
  const meta = await sharp(buf, { failOn: "error" }).metadata();
  const width = meta.width ?? 0;
  const height = meta.height ?? 0;
  return (meta.orientation ?? 1) >= 5 ? { width: height, height: width } : { width, height };
}

/** true si large saldría igual a standard: la imagen entra en las dos cajas sin achicarse. */
export function largeEqualsStandard(size: { width: number; height: number }, config: Config): boolean {
  const { standard, large } = config.variants;
  const fits = (box: { maxWidth: number; maxHeight: number }) =>
    size.width > 0 && size.height > 0 && size.width <= box.maxWidth && size.height <= box.maxHeight;
  return fits(standard) && fits(large) && standard.quality === large.quality;
}
