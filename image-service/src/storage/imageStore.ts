/**
 * Almacenamiento de imágenes. El resto del servicio solo conoce esta interfaz: pasar a un
 * almacenamiento de objetos (S3, R2…) es escribir otra implementación, sin tocar la API ni
 * Spring.
 */
import type { Readable } from "node:stream";
import type { Category, ImageMeta, Variant } from "../types/images.js";

export interface StoredVariant {
  stream: Readable;
  size: number;
}

export interface ImageStore {
  /** Prepara el almacenamiento (carpetas, permisos, restos de escrituras cortadas). */
  init(): Promise<void>;
  /** Guarda la imagen completa de forma atómica. Devuelve false si el id ya existe. */
  put(meta: ImageMeta, variants: Record<Variant, Buffer>): Promise<boolean>;
  getMeta(category: Category, id: string): Promise<ImageMeta | null>;
  openVariant(category: Category, id: string, variant: Variant): Promise<StoredVariant | null>;
  /** Borra la imagen y todas sus variantes. Devuelve false si no existía. */
  delete(category: Category, id: string): Promise<boolean>;
  /** Imágenes creadas antes de `olderThan`, para buscar huérfanas. */
  list(category: Category, olderThan: Date, limit: number): Promise<Array<{ id: string; createdAt: string }>>;
}
