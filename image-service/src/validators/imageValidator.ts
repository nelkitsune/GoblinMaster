/**
 * Validación de un archivo recibido, antes de decodificarlo entero.
 *
 * 1. Tamaño: vacío o más grande que el límite.
 * 2. Firma binaria: solo JPEG, PNG y WebP. Todo lo demás (SVG, XML, HTML, PDF, ZIP, GIF,
 *    ejecutables…) se rechaza acá, sin pasar por sharp: libvips sabe leer SVG y no debe ni
 *    intentarlo. No se mira la extensión ni el Content-Type: el cliente puede mentir en los dos.
 * 3. Cabecera según sharp: el formato que lee tiene que coincidir con la firma, y la imagen no
 *    puede ser animada.
 * 4. Dimensiones: mínimas, máximas, megapíxeles y proporción. Se controlan con la cabecera,
 *    antes de reservar memoria para los píxeles (bombas de descompresión).
 */
import sharp, { type Metadata } from "sharp";
import type { Config } from "../config/env.js";
import { AppError } from "../errors.js";
import type { InputFormat } from "../types/images.js";

export interface ValidatedImage {
  format: InputFormat;
  width: number;
  height: number;
  hasAlpha: boolean;
}

/** Formato según los primeros bytes, o null si no es uno de los permitidos. */
export function detectFormat(buf: Buffer): InputFormat | null {
  if (buf.length >= 3 && buf[0] === 0xff && buf[1] === 0xd8 && buf[2] === 0xff) return "jpeg";
  if (
    buf.length >= 8 &&
    buf.subarray(0, 8).equals(Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]))
  ) {
    return "png";
  }
  if (buf.length >= 12 && buf.toString("latin1", 0, 4) === "RIFF" && buf.toString("latin1", 8, 12) === "WEBP") {
    return "webp";
  }
  return null;
}

/** Qué parece ser un archivo rechazado. Solo para el log: al cliente no se le da el detalle. */
export function describeRejected(buf: Buffer): string {
  const head = buf
    .subarray(0, 512)
    .toString("latin1")
    .replace(/^ï»¿/, "") // BOM de UTF-8 leído como latin1
    .trimStart()
    .toLowerCase();
  if (head.startsWith("<svg") || head.includes("<svg")) return "svg";
  if (head.startsWith("<?xml")) return "xml";
  if (head.startsWith("<!doctype html") || head.startsWith("<html") || head.startsWith("<")) return "html";
  if (buf.toString("latin1", 0, 5) === "%PDF-") return "pdf";
  if (buf[0] === 0x50 && buf[1] === 0x4b) return "zip";
  if (buf[0] === 0x1f && buf[1] === 0x8b) return "gzip";
  if (buf[0] === 0x4d && buf[1] === 0x5a) return "exe";
  if (buf.toString("latin1", 0, 4) === "\x7fELF") return "elf";
  if (buf.toString("latin1", 0, 4) === "GIF8") return "gif";
  if (buf.toString("latin1", 4, 8) === "ftyp") return "iso-bmff";
  return "unknown";
}

export async function validateImage(buf: Buffer, limits: Config["limits"]): Promise<ValidatedImage> {
  if (buf.length === 0) throw new AppError("file_empty", "Archivo vacío");
  if (buf.length > limits.maxUploadBytes) throw new AppError("file_too_large", "Archivo demasiado grande");

  const format = detectFormat(buf);
  if (!format) throw new AppError("unsupported_format", `Formato no permitido (${describeRejected(buf)})`);

  // En PNG, las dimensiones se leen de la cabecera IHDR antes de pasar el archivo a sharp:
  // libspng rechaza por su cuenta las enormes, pero así el error dice qué pasó.
  if (format === "png") {
    if (buf.length < 24 || buf.toString("latin1", 12, 16) !== "IHDR") {
      throw new AppError("corrupt_image", "Cabecera PNG inválida");
    }
    checkDimensions(buf.readUInt32BE(16), buf.readUInt32BE(20), limits);
  }

  let meta: Metadata;
  try {
    // Solo lee la cabecera: no decodifica los píxeles.
    meta = await sharp(buf, { failOn: "error" }).metadata();
  } catch {
    throw new AppError("corrupt_image", "No se pudo leer la cabecera de la imagen");
  }

  if (meta.format !== format) {
    throw new AppError("unsupported_format", `El contenido (${String(meta.format)}) no coincide con la firma (${format})`);
  }
  if ((meta.pages ?? 1) > 1) throw new AppError("unsupported_format", "Imágenes animadas no permitidas");

  const { width, height } = meta;
  if (!width || !height) throw new AppError("corrupt_image", "La imagen no declara sus dimensiones");
  checkDimensions(width, height, limits);

  return { format, width, height, hasAlpha: meta.hasAlpha === true };
}

function checkDimensions(width: number, height: number, limits: Config["limits"]): void {
  if (width === 0 || height === 0) throw new AppError("corrupt_image", "Dimensiones inválidas");
  if (width < limits.minDimension || height < limits.minDimension) {
    throw new AppError("invalid_dimensions", "Imagen demasiado chica");
  }
  if (width > limits.maxDimension || height > limits.maxDimension) {
    throw new AppError("invalid_dimensions", "Imagen demasiado grande");
  }
  if (width * height > limits.maxMegapixels * 1_000_000) {
    throw new AppError("invalid_dimensions", "Demasiados píxeles");
  }
  if (Math.max(width, height) / Math.min(width, height) > limits.maxAspectRatio) {
    throw new AppError("invalid_dimensions", "Proporción fuera de rango");
  }
}
