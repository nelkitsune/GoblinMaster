/** Tipos compartidos del servicio. */

/** Carpetas de almacenamiento. Los PNJ son personajes (un PJ puede pasar a PNJ), van en `characters`. */
export const CATEGORIES = ["users", "campaigns", "characters", "misc"] as const;
export type Category = (typeof CATEGORIES)[number];

export const VARIANTS = ["thumb", "standard", "large"] as const;
export type Variant = (typeof VARIANTS)[number];

/** `public`: cualquiera con la URL. `signed`: solo con una URL firmada vigente. */
export const VISIBILITIES = ["public", "signed"] as const;
export type Visibility = (typeof VISIBILITIES)[number];

export type InputFormat = "jpeg" | "png" | "webp";

export interface VariantInfo {
  width: number;
  height: number;
  bytes: number;
  /**
   * La variante saldría idéntica a otra (la imagen entra entera en la caja más chica): no se
   * guarda un archivo propio y se entrega el de esa otra variante.
   */
  sameAs?: Variant;
}

/** Lo que se guarda junto a las variantes (`meta.json`). No incluye el nombre original del archivo. */
export interface ImageMeta {
  id: string;
  category: Category;
  visibility: Visibility;
  format: "webp";
  inputFormat: InputFormat;
  /** SHA-256 del archivo recibido: hace idempotente la subida con el mismo id. */
  sourceSha256: string;
  width: number;
  height: number;
  hasAlpha: boolean;
  originalBytes: number;
  variants: Record<Variant, VariantInfo>;
  createdAt: string;
}

export const isCategory = (v: unknown): v is Category => (CATEGORIES as readonly unknown[]).includes(v);
export const isVariant = (v: unknown): v is Variant => (VARIANTS as readonly unknown[]).includes(v);
export const isVisibility = (v: unknown): v is Visibility => (VISIBILITIES as readonly unknown[]).includes(v);

/** UUID v4 en minúsculas. Es el único formato de id aceptado: nunca se arma una ruta con otra cosa. */
const UUID_V4 = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;
export const isImageId = (v: unknown): v is string => typeof v === "string" && UUID_V4.test(v);
