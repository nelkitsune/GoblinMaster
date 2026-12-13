import { randomUUID } from "node:crypto";
import fs from "node:fs/promises";
import path from "node:path";
import { describe, expect, it } from "vitest";
import { LocalDiskStore } from "../src/storage/localDiskStore.js";
import type { ImageMeta } from "../src/types/images.js";
import * as f from "./helpers/fixtures.js";
import { auth, tempDir, testApp, upload } from "./helpers/testApp.js";

const meta = (id: string): ImageMeta => ({
  id,
  category: "users",
  visibility: "public",
  format: "webp",
  inputFormat: "png",
  sourceSha256: "x",
  width: 1,
  height: 1,
  hasAlpha: false,
  originalBytes: 1,
  variants: {
    thumb: { width: 1, height: 1, bytes: 1 },
    standard: { width: 1, height: 1, bytes: 1 },
    large: { width: 1, height: 1, bytes: 1 },
  },
  createdAt: new Date().toISOString(),
});
const data = { thumb: Buffer.from("t"), standard: Buffer.from("s"), large: Buffer.from("l") };

describe("IS-01 almacenamiento en disco", () => {
  it("init crea las categorías y limpia escrituras cortadas", async () => {
    const dir = await tempDir();
    await fs.mkdir(path.join(dir, ".tmp", "resto-de-un-corte"), { recursive: true });
    const store = new LocalDiskStore(dir);
    await store.init();
    expect((await fs.readdir(dir)).sort()).toEqual([".tmp", ".trash", "campaigns", "characters", "misc", "users"]);
    expect(await fs.readdir(path.join(dir, ".tmp"))).toEqual([]);
  });

  it("put no pisa una imagen existente", async () => {
    const store = new LocalDiskStore(await tempDir());
    await store.init();
    const id = randomUUID();
    expect(await store.put(meta(id), data)).toBe(true);
    expect(await store.put(meta(id), { ...data, thumb: Buffer.from("otro") })).toBe(false);
    const file = await store.openVariant("users", id, "thumb");
    const chunks: Buffer[] = [];
    for await (const c of file!.stream) chunks.push(c as Buffer);
    expect(Buffer.concat(chunks).toString()).toBe("t");
  });

  it("rechaza ids que no son UUID v4, aunque se llame directo", async () => {
    const store = new LocalDiskStore(await tempDir());
    await store.init();
    for (const bad of ["../../etc", "..", "abc", `${randomUUID()}/../x`]) {
      await expect(store.getMeta("users", bad)).rejects.toMatchObject({ code: "invalid_request" });
      await expect(store.put({ ...meta(bad) }, data)).rejects.toMatchObject({ code: "invalid_request" });
    }
    await expect(store.list("../etc" as never, new Date(), 10)).rejects.toMatchObject({ code: "invalid_request" });
  });

  it.skipIf(process.platform === "win32")("permisos restrictivos: carpetas 0700 y archivos 0600, sin ejecución", async () => {
    const dir = await tempDir();
    const store = new LocalDiskStore(dir);
    await store.init();
    const id = randomUUID();
    await store.put(meta(id), data);
    expect((await fs.stat(path.join(dir, "users", id))).mode & 0o777).toBe(0o700);
    for (const name of ["thumb.webp", "meta.json"]) {
      expect((await fs.stat(path.join(dir, "users", id, name))).mode & 0o777).toBe(0o600);
    }
  });
});

describe("IS-02 persistencia", () => {
  it("las imágenes sobreviven a un reinicio del servicio", async () => {
    const first = await testApp();
    const id = randomUUID();
    const res = await first.app.inject({ method: "PUT", url: `/internal/images/campaigns/${id}`, ...upload(await f.jpeg()) });
    expect(res.statusCode).toBe(201);
    await first.app.close();

    const second = await testApp({}, first.dir);
    expect((await second.app.inject({ url: `/media/campaigns/${id}/large` })).statusCode).toBe(200);
    expect((await second.app.inject({ url: `/internal/images/campaigns/${id}`, headers: auth() })).json().id).toBe(id);
    await second.app.close();
    await fs.rm(first.dir, { recursive: true, force: true });
  });
});

describe("IS-04 variantes reutilizadas", () => {
  it("guarda una sola vez la variante repetida; lo guardado antes y un sameAs alterado se resuelven bien", async () => {
    const { app, dir } = await testApp();
    const store = new LocalDiskStore(dir);

    // Con sameAs: no hay large.webp y se entrega el de standard.
    const reused = randomUUID();
    const m = meta(reused);
    m.variants.large = { ...m.variants.standard, sameAs: "standard" };
    expect(await store.put(m, data)).toBe(true);
    expect((await fs.readdir(path.join(dir, "users", reused))).sort()).toEqual(["meta.json", "standard.webp", "thumb.webp"]);
    expect((await app.inject({ url: `/media/users/${reused}/large` })).rawPayload.toString()).toBe("s");

    // Como se guardaba antes (tres archivos, sin sameAs): large entrega su propio archivo.
    const old = randomUUID();
    await store.put(meta(old), data);
    expect((await app.inject({ url: `/media/users/${old}/large` })).rawPayload.toString()).toBe("l");

    // Un meta.json alterado no lleva a otro archivo: sameAs inválido o en cadena se ignora.
    for (const sameAs of ["../../etc/passwd", "large", "thumb"]) {
      const id = randomUUID();
      const bad = meta(id);
      bad.variants.thumb = { ...bad.variants.thumb, sameAs: "standard" };
      await store.put(bad, data);
      const file = path.join(dir, "users", id, "meta.json");
      const json = JSON.parse(await fs.readFile(file, "utf8"));
      json.variants.large.sameAs = sameAs;
      await fs.writeFile(file, JSON.stringify(json));
      const res = await app.inject({ url: `/media/users/${id}/large` });
      expect(res.statusCode).toBe(200);
      expect(res.rawPayload.toString()).toBe("l");
    }
    await app.close();
    await fs.rm(dir, { recursive: true, force: true });
  });
});

describe("IS-03 límites de pedidos", () => {
  it("con el límite por minuto superado responde 429", async () => {
    const { app, dir } = await testApp({ RATE_LIMIT_MEDIA_PER_MINUTE: "3" });
    const id = randomUUID();
    const codes: number[] = [];
    for (let i = 0; i < 5; i++) codes.push((await app.inject({ url: `/media/users/${id}/thumb` })).statusCode);
    expect(codes).toEqual([404, 404, 404, 429, 429]);
    const last = await app.inject({ url: `/media/users/${id}/thumb` });
    expect(last.json().error.code).toBe("rate_limited");
    await app.close();
    await fs.rm(dir, { recursive: true, force: true });
  });

  it("procesa una imagen grande sin caerse y sigue respondiendo", async () => {
    const { app, dir } = await testApp();
    // 6000 × 6000 = 36 MP: dentro de los límites, pero pesada de decodificar.
    const heavy = await f.png(6000, 6000);
    const before = process.memoryUsage().rss;
    const res = await app.inject({ method: "PUT", url: `/internal/images/misc/${randomUUID()}`, ...upload(heavy) });
    expect(res.statusCode).toBe(201);
    expect(res.json().variants.large).toMatchObject({ width: 1920, height: 1920 });
    expect((await app.inject({ url: "/health" })).statusCode).toBe(200);
    // Sin caché de libvips, la memoria no queda retenida por la imagen procesada.
    expect(process.memoryUsage().rss - before).toBeLessThan(400 * 1024 * 1024);
    await app.close();
    await fs.rm(dir, { recursive: true, force: true });
  });
});
