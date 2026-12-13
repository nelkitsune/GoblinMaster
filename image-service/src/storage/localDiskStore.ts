/**
 * Almacenamiento en disco local (un volumen persistente en Docker).
 *
 *   {root}/{category}/{id}/meta.json
 *   {root}/{category}/{id}/{thumb|standard|large}.webp
 *
 * - Las rutas se arman solo con una categoría de la lista y un UUID v4 validado: nunca con un
 *   nombre de archivo ni con texto del cliente. Además, cada ruta se comprueba contra la raíz.
 * - Escritura atómica: todo se escribe en `.tmp/` y la carpeta se mueve a su lugar con un solo
 *   `rename`. Nadie ve una imagen a medias, y un corte deja solo basura en `.tmp/`.
 * - Borrado: la carpeta se mueve a `.trash/` y después se elimina; desde el primer paso deja de
 *   servirse.
 * - Permisos: carpetas 0700 y archivos 0600 (sin ejecución). En Windows no aplican.
 * - La raíz tiene que estar fuera de cualquier carpeta pública: el servicio no sirve archivos
 *   estáticos, solo las variantes por su endpoint.
 */
import { randomBytes } from "node:crypto";
import { createReadStream } from "node:fs";
import fs from "node:fs/promises";
import path from "node:path";
import { AppError } from "../errors.js";
import { CATEGORIES, VARIANTS, isImageId, type Category, type ImageMeta, type Variant } from "../types/images.js";
import type { ImageStore, StoredVariant } from "./imageStore.js";

const DIR_MODE = 0o700;
const FILE_MODE = 0o600;

const isNotFound = (e: unknown) => (e as NodeJS.ErrnoException)?.code === "ENOENT";

export class LocalDiskStore implements ImageStore {
  private readonly tmpDir: string;
  private readonly trashDir: string;

  constructor(private readonly root: string) {
    this.tmpDir = path.join(root, ".tmp");
    this.trashDir = path.join(root, ".trash");
  }

  async init(): Promise<void> {
    await fs.mkdir(this.root, { recursive: true, mode: DIR_MODE });
    for (const dir of [this.tmpDir, this.trashDir]) {
      // Restos de una escritura o un borrado cortados por un reinicio.
      await fs.rm(dir, { recursive: true, force: true });
      await fs.mkdir(dir, { mode: DIR_MODE });
    }
    for (const category of CATEGORIES) {
      await fs.mkdir(path.join(this.root, category), { recursive: true, mode: DIR_MODE });
    }
  }

  async put(meta: ImageMeta, variants: Record<Variant, Buffer>): Promise<boolean> {
    const target = this.imageDir(meta.category, meta.id);
    if (await exists(target)) return false;

    const staging = path.join(this.tmpDir, `${meta.id}-${randomBytes(6).toString("hex")}`);
    await fs.mkdir(staging, { mode: DIR_MODE });
    try {
      for (const variant of VARIANTS) {
        if (meta.variants[variant]?.sameAs) continue; // se entrega el archivo de la otra variante
        await fs.writeFile(path.join(staging, `${variant}.webp`), variants[variant], { mode: FILE_MODE, flag: "wx" });
      }
      await fs.writeFile(path.join(staging, "meta.json"), JSON.stringify(meta), { mode: FILE_MODE, flag: "wx" });
      try {
        await fs.rename(staging, target);
      } catch (e) {
        // Otro pedido con el mismo id ganó la carrera.
        if (await exists(target)) return false;
        throw e;
      }
      return true;
    } finally {
      await fs.rm(staging, { recursive: true, force: true });
    }
  }

  async getMeta(category: Category, id: string): Promise<ImageMeta | null> {
    try {
      const raw = await fs.readFile(path.join(this.imageDir(category, id), "meta.json"), "utf8");
      const meta = JSON.parse(raw) as ImageMeta;
      return meta.id === id && meta.category === category ? meta : null;
    } catch (e) {
      if (isNotFound(e)) return null;
      throw e;
    }
  }

  async openVariant(category: Category, id: string, variant: Variant): Promise<StoredVariant | null> {
    const file = path.join(this.imageDir(category, id), `${variant}.webp`);
    try {
      const stat = await fs.stat(file);
      if (!stat.isFile()) return null;
      return { stream: createReadStream(file), size: stat.size };
    } catch (e) {
      if (isNotFound(e)) return null;
      throw e;
    }
  }

  async delete(category: Category, id: string): Promise<boolean> {
    const source = this.imageDir(category, id);
    const trash = path.join(this.trashDir, `${id}-${randomBytes(6).toString("hex")}`);
    try {
      await fs.rename(source, trash);
    } catch (e) {
      if (isNotFound(e)) return false;
      throw e;
    }
    await fs.rm(trash, { recursive: true, force: true });
    return true;
  }

  async list(category: Category, olderThan: Date, limit: number) {
    const dir = this.categoryDir(category);
    const found: Array<{ id: string; createdAt: string }> = [];
    for (const entry of await fs.readdir(dir, { withFileTypes: true })) {
      if (found.length >= limit) break;
      if (!entry.isDirectory() || !isImageId(entry.name)) continue;
      const meta = await this.getMeta(category, entry.name).catch(() => null);
      const createdAt = meta?.createdAt ?? (await fs.stat(path.join(dir, entry.name))).mtime.toISOString();
      if (new Date(createdAt) < olderThan) found.push({ id: entry.name, createdAt });
    }
    return found;
  }

  private categoryDir(category: Category): string {
    if (!(CATEGORIES as readonly string[]).includes(category)) throw new AppError("invalid_request", "Categoría inválida");
    return path.join(this.root, category);
  }

  private imageDir(category: Category, id: string): string {
    if (!isImageId(id)) throw new AppError("invalid_request", "Id inválido");
    const dir = path.join(this.categoryDir(category), id);
    // Defensa en profundidad: con las validaciones de arriba no puede pasar.
    if (!dir.startsWith(this.root + path.sep)) throw new AppError("invalid_request", "Ruta fuera del almacenamiento");
    return dir;
  }
}

async function exists(p: string): Promise<boolean> {
  try {
    await fs.access(p);
    return true;
  } catch {
    return false;
  }
}
