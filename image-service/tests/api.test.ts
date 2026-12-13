import { randomUUID } from "node:crypto";
import fs from "node:fs/promises";
import path from "node:path";
import type { FastifyInstance } from "fastify";
import sharp from "sharp";
import { afterAll, beforeAll, describe, expect, it } from "vitest";
import * as f from "./helpers/fixtures.js";
import { auth, PREVIOUS_TOKEN, signedQuery, OLD_SIGNING_SECRET, testApp, upload } from "./helpers/testApp.js";

let app: FastifyInstance;
let dir: string;

beforeAll(async () => {
  ({ app, dir } = await testApp());
});
afterAll(async () => {
  await app.close();
  await fs.rm(dir, { recursive: true, force: true });
});

const put = (category: string, id: string, body: Buffer, query = "") =>
  app.inject({ method: "PUT", url: `/internal/images/${category}/${id}${query}`, ...upload(body) });

describe("IA-01 subida", () => {
  it("guarda, responde 201 con las variantes y las métricas", async () => {
    const id = randomUUID();
    const res = await put("campaigns", id, await f.jpeg(2400, 1600));
    expect(res.statusCode).toBe(201);
    const body = res.json();
    expect(body).toMatchObject({
      id,
      category: "campaigns",
      visibility: "public",
      format: "webp",
      width: 1920,
      height: 1280,
      variants: {
        thumb: { path: `/media/campaigns/${id}/thumb`, width: 300, height: 200 },
        standard: { path: `/media/campaigns/${id}/standard`, width: 1200, height: 800 },
        large: { path: `/media/campaigns/${id}/large`, width: 1920, height: 1280 },
      },
    });
    expect(body.processing.reductionPct).toBeGreaterThan(0);
    expect(body.processing.processingMs).toBeGreaterThanOrEqual(0);
    expect(body).not.toHaveProperty("sourceSha256");
  });

  it("los nombres en disco los genera el servicio: solo el id y las variantes", async () => {
    const id = randomUUID();
    await put("users", id, await f.png(1600, 1600));
    expect((await fs.readdir(path.join(dir, "users", id))).sort()).toEqual([
      "large.webp",
      "meta.json",
      "standard.webp",
      "thumb.webp",
    ]);
    // IA-09: una imagen chica guarda una sola vez la variante que large repetiría.
    const small = randomUUID();
    const res = await put("users", small, await f.png(400, 400));
    expect((await fs.readdir(path.join(dir, "users", small))).sort()).toEqual(["meta.json", "standard.webp", "thumb.webp"]);
    const body = res.json();
    expect(body.variants.large).toMatchObject({ width: 400, height: 400, sameAs: "standard" });
    expect(body.storedBytes).toBe(body.variants.thumb.bytes + body.variants.standard.bytes);
    const large = await app.inject({ url: `/media/users/${small}/large` });
    const standard = await app.inject({ url: `/media/users/${small}/standard` });
    expect(large.statusCode).toBe(200);
    expect(large.headers["content-type"]).toBe("image/webp");
    expect(large.rawPayload.equals(standard.rawPayload)).toBe(true);
    expect(large.headers.etag).not.toBe(standard.headers.etag);
    expect(await fs.readdir(path.join(dir, ".tmp"))).toEqual([]);
  });

  it("idempotente: el mismo archivo con el mismo id devuelve 200 y la misma imagen", async () => {
    const id = randomUUID();
    const file = await f.png(500, 300);
    const first = await put("characters", id, file);
    const second = await put("characters", id, file);
    expect(first.statusCode).toBe(201);
    expect(second.statusCode).toBe(200);
    expect(second.json().createdAt).toBe(first.json().createdAt);
  });

  it("otro archivo con un id existente: 409, sin pisar el original", async () => {
    const id = randomUUID();
    await put("characters", id, await f.png(500, 300));
    const res = await put("characters", id, await f.png(600, 300));
    expect(res.statusCode).toBe(409);
    expect(res.json().error.code).toBe("conflict");
    const meta = await app.inject({ url: `/internal/images/characters/${id}`, headers: auth() });
    expect(meta.json().width).toBe(500);
  });

  it("guarda la visibilidad pedida", async () => {
    const id = randomUUID();
    const res = await put("characters", id, await f.png(), "?visibility=signed");
    expect(res.json().visibility).toBe("signed");
  });
});

describe("IA-02 rechazos de la subida", () => {
  it.each([
    ["SVG", () => f.svg, 415, "unsupported_format"],
    ["SVG renombrado como PNG", () => f.svgNoXmlDecl, 415, "unsupported_format"],
    ["HTML renombrado como JPG", () => f.html, 415, "unsupported_format"],
    ["ejecutable renombrado como imagen", () => f.exe, 415, "unsupported_format"],
    ["PDF", () => f.pdf, 415, "unsupported_format"],
    ["GIF", () => f.gif, 415, "unsupported_format"],
    ["corrupto", () => f.fakeJpeg, 422, "corrupt_image"],
    ["PNG cortado", f.truncatedPng, 422, "corrupt_image"],
    ["bomba de descompresión", () => f.pngClaiming(20_000, 20_000), 422, "invalid_dimensions"],
  ])("%s → %i", async (_name, make, status, code) => {
    const id = randomUUID();
    const res = await put("users", id, await make());
    expect(res.statusCode).toBe(status);
    expect(res.json().error.code).toBe(code);
    // Nada queda guardado.
    await expect(fs.access(path.join(dir, "users", id))).rejects.toThrow();
  });

  it("vacío → 400", async () => {
    const res = await app.inject({
      method: "PUT",
      url: `/internal/images/users/${randomUUID()}`,
      headers: { ...auth(), "content-type": "application/octet-stream" },
    });
    expect(res.statusCode).toBe(400);
    expect(res.json().error.code).toBe("file_empty");
  });

  it("MIME declarado por el cliente (image/png): no se acepta; el archivo va crudo", async () => {
    const res = await app.inject({
      method: "PUT",
      url: `/internal/images/users/${randomUUID()}`,
      headers: { ...auth(), "content-type": "image/png" },
      payload: await f.png(),
    });
    expect(res.statusCode).toBe(415);
  });

  it("JSON en lugar del archivo → 415", async () => {
    const res = await app.inject({
      method: "PUT",
      url: `/internal/images/users/${randomUUID()}`,
      headers: auth(),
      payload: { file: "x" },
    });
    expect(res.statusCode).toBe(415);
    expect(res.json().error.code).toBe("unsupported_media_type");
  });

  it("más grande que el límite → 413", async () => {
    const res = await put("users", randomUUID(), Buffer.alloc(5 * 1024 * 1024 + 1, 1));
    expect(res.statusCode).toBe(413);
    expect(res.json().error.code).toBe("file_too_large");
  });

  it.each([
    ["id que no es UUID", "users/no-es-un-uuid"],
    ["UUID en mayúsculas", `users/${randomUUID().toUpperCase()}`],
    ["categoría desconocida", `avatars/${randomUUID()}`],
    ["path traversal en la categoría", `..%2F..%2Fetc/${randomUUID()}`],
    ["path traversal en el id", "users/..%2F..%2F..%2Fetc%2Fpasswd"],
  ])("%s → 400 o 404, sin escribir fuera", async (_name, route) => {
    const res = await app.inject({ method: "PUT", url: `/internal/images/${route}`, ...upload(await f.png()) });
    expect([400, 404]).toContain(res.statusCode);
    const outside = await fs.readdir(path.dirname(dir));
    expect(outside.some((n) => n === "etc" || n === "passwd")).toBe(false);
  });
});

describe("IA-03 autenticación del servicio", () => {
  const id = randomUUID();

  it.each([
    ["sin token", {}],
    ["token incorrecto", auth("x".repeat(40))],
    ["token en la query, no en el header", {}],
  ])("%s → 401 en todas las rutas internas", async (_name, headers) => {
    for (const [method, url] of [
      ["PUT", `/internal/images/users/${id}?token=${"x".repeat(40)}`],
      ["GET", `/internal/images/users/${id}`],
      ["DELETE", `/internal/images/users/${id}`],
      ["GET", `/internal/images/users?olderThan=2030-01-01T00:00:00Z`],
      ["GET", "/internal/openapi.json"],
    ] as const) {
      const res = await app.inject({ method, url, headers: { ...headers, "content-type": "application/octet-stream" }, payload: method === "PUT" ? await f.png() : undefined });
      expect(res.statusCode, `${method} ${url}`).toBe(401);
      expect(res.json().error.code).toBe("unauthorized");
    }
  });

  it("acepta el token anterior durante una rotación", async () => {
    const res = await app.inject({ url: `/internal/images/users/${randomUUID()}`, headers: auth(PREVIOUS_TOKEN) });
    expect(res.statusCode).toBe(404);
  });

  it("sin token no se puede borrar", async () => {
    const id2 = randomUUID();
    await put("users", id2, await f.png());
    const res = await app.inject({ method: "DELETE", url: `/internal/images/users/${id2}` });
    expect(res.statusCode).toBe(401);
    expect((await app.inject({ url: `/media/users/${id2}/thumb` })).statusCode).toBe(200);
  });
});

describe("IA-04 entrega", () => {
  let publicId: string;
  let signedId: string;

  beforeAll(async () => {
    publicId = randomUUID();
    signedId = randomUUID();
    await put("campaigns", publicId, await f.jpeg(1600, 900));
    await put("characters", signedId, await f.pngWithTransparency(), "?visibility=signed");
  });

  it("pública: 200, WebP, cabeceras de seguridad y caché", async () => {
    const res = await app.inject({ url: `/media/campaigns/${publicId}/standard` });
    expect(res.statusCode).toBe(200);
    expect(res.headers["content-type"]).toBe("image/webp");
    expect(res.headers["x-content-type-options"]).toBe("nosniff");
    expect(res.headers["content-security-policy"]).toContain("default-src 'none'");
    expect(res.headers["content-security-policy"]).toContain("sandbox");
    expect(res.headers["cache-control"]).toMatch(/^public, max-age=\d+$/);
    expect(res.headers["x-robots-tag"]).toContain("noindex");
    const meta = await sharp(res.rawPayload).metadata();
    expect([meta.format, meta.width, meta.height]).toEqual(["webp", 1200, 675]);
  });

  it("cada variante devuelve su tamaño", async () => {
    for (const [variant, width] of [["thumb", 300], ["standard", 1200], ["large", 1600]] as const) {
      const res = await app.inject({ url: `/media/campaigns/${publicId}/${variant}` });
      expect((await sharp(res.rawPayload).metadata()).width).toBe(width);
    }
  });

  it("HEAD responde sin cuerpo", async () => {
    const res = await app.inject({ method: "HEAD", url: `/media/campaigns/${publicId}/thumb` });
    expect(res.statusCode).toBe(200);
    expect(res.body).toBe("");
  });

  it("ETag: con If-None-Match responde 304", async () => {
    const first = await app.inject({ url: `/media/campaigns/${publicId}/thumb` });
    const res = await app.inject({
      url: `/media/campaigns/${publicId}/thumb`,
      headers: { "if-none-match": first.headers.etag as string },
    });
    expect(res.statusCode).toBe(304);
  });

  it("privada sin firma: 404 (no confirma que existe)", async () => {
    const res = await app.inject({ url: `/media/characters/${signedId}/thumb` });
    expect(res.statusCode).toBe(404);
    expect(res.json().error.code).toBe("not_found");
  });

  it("privada con firma vigente: 200 y caché privada", async () => {
    const res = await app.inject({ url: `/media/characters/${signedId}/thumb?${signedQuery("characters", signedId)}` });
    expect(res.statusCode).toBe(200);
    expect(res.headers["cache-control"]).toMatch(/^private, max-age=\d+$/);
  });

  it("la firma vale para cualquier variante de la misma imagen", async () => {
    const q = signedQuery("characters", signedId);
    for (const v of ["thumb", "standard", "large"]) {
      expect((await app.inject({ url: `/media/characters/${signedId}/${v}?${q}` })).statusCode).toBe(200);
    }
  });

  it("la clave anterior sigue sirviendo durante la rotación", async () => {
    const q = signedQuery("characters", signedId, 3600, "k1", OLD_SIGNING_SECRET);
    expect((await app.inject({ url: `/media/characters/${signedId}/thumb?${q}` })).statusCode).toBe(200);
  });

  it("privada con firma vencida, de otra imagen, de otra clave o más larga que el máximo: 404", async () => {
    const queries = [
      signedQuery("characters", signedId, -10),
      signedQuery("characters", randomUUID()),
      signedQuery("characters", signedId, 3600, "k2", "otra-clave-de-32-caracteres-o-mas!!"),
      signedQuery("characters", signedId, 72 * 3600),
      signedQuery("users", signedId),
    ];
    for (const q of queries) {
      const res = await app.inject({ url: `/media/characters/${signedId}/thumb?${q}` });
      expect(res.statusCode, q).toBe(404);
    }
  });

  it("una imagen pública no necesita firma y una firma basura no la rompe", async () => {
    const res = await app.inject({ url: `/media/campaigns/${publicId}/thumb?exp=1&kid=x&sig=y` });
    expect(res.statusCode).toBe(200);
  });

  it.each([
    ["id inválido", "campaigns/123/thumb"],
    ["variante inexistente", "campaigns/ID/original"],
    ["categoría inexistente", "secret/ID/thumb"],
    ["categoría equivocada", "users/ID/thumb"],
    ["path traversal", "campaigns/..%2F..%2F..%2Fetc%2Fpasswd/thumb"],
    ["path traversal en la variante", "campaigns/ID/..%2Fmeta.json"],
    ["meta.json como variante", "campaigns/ID/meta"],
  ])("%s → 404", async (_name, route) => {
    const res = await app.inject({ url: `/media/${route.replace("ID", publicId)}` });
    expect(res.statusCode).toBe(404);
    expect(res.headers["content-type"]).not.toContain("image");
  });

  it("los endpoints internos no aparecen bajo /media", async () => {
    expect((await app.inject({ url: `/media/../internal/openapi.json` })).statusCode).toBe(401);
    expect((await app.inject({ url: `/internal/images/campaigns/${publicId}` })).statusCode).toBe(401);
  });
});

describe("IA-05 metadatos, listado y borrado", () => {
  it("metadatos sin datos internos", async () => {
    const id = randomUUID();
    await put("users", id, await f.png(640, 480));
    const res = await app.inject({ url: `/internal/images/users/${id}`, headers: auth() });
    expect(res.statusCode).toBe(200);
    const body = res.json();
    expect(body).toMatchObject({ id, width: 640, height: 480, format: "webp" });
    // 640 × 480 entra en standard: large no ocupa lugar propio.
    expect(body.variants.large.sameAs).toBe("standard");
    expect(body.storedBytes).toBe(body.variants.thumb.bytes + body.variants.standard.bytes);
    expect(JSON.stringify(body)).not.toContain(dir);
  });

  it("borrar: 204, deja de servirse y un segundo borrado da 404", async () => {
    const id = randomUUID();
    await put("campaigns", id, await f.png());
    const del = await app.inject({ method: "DELETE", url: `/internal/images/campaigns/${id}`, headers: auth() });
    expect(del.statusCode).toBe(204);
    expect((await app.inject({ url: `/media/campaigns/${id}/thumb` })).statusCode).toBe(404);
    await expect(fs.access(path.join(dir, "campaigns", id))).rejects.toThrow();
    const again = await app.inject({ method: "DELETE", url: `/internal/images/campaigns/${id}`, headers: auth() });
    expect(again.statusCode).toBe(404);
  });

  it("lista las creadas antes de una fecha", async () => {
    const id = randomUUID();
    await put("misc", id, await f.png());
    const future = await app.inject({
      url: `/internal/images/misc?olderThan=${new Date(Date.now() + 60_000).toISOString()}`,
      headers: auth(),
    });
    expect(future.json().items.map((i: { id: string }) => i.id)).toContain(id);
    const past = await app.inject({ url: `/internal/images/misc?olderThan=2020-01-01T00:00:00Z`, headers: auth() });
    expect(past.json().items).toEqual([]);
  });

  it("OpenAPI con token", async () => {
    const res = await app.inject({ url: "/internal/openapi.json", headers: auth() });
    expect(res.statusCode).toBe(200);
    expect(Object.keys(res.json().paths)).toEqual(
      expect.arrayContaining(["/internal/images/{category}/{id}", "/media/{category}/{id}/{variant}"]),
    );
  });
});

describe("IA-06 salud y rutas desconocidas", () => {
  it("health", async () => {
    expect((await app.inject({ url: "/health" })).json()).toEqual({ status: "ok" });
  });

  it("ruta desconocida: 404 con el formato de error", async () => {
    const res = await app.inject({ url: "/uploads/algo.png" });
    expect(res.statusCode).toBe(404);
    expect(res.json().error.code).toBe("not_found");
  });
});
