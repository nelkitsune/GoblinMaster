import { describe, expect, it } from "vitest";
import { ConfigError, loadConfig } from "../src/config/env.js";
import { createServiceAuthenticator } from "../src/security/serviceAuth.js";
import { createSignatureVerifier, sign } from "../src/security/signedUrl.js";
import { JobLimiter } from "../src/services/jobLimiter.js";

const ID = "0f8fad5b-d9cb-469f-a165-70867728950e";
const key = { id: "k2", secret: Buffer.from("s".repeat(32)) };
const oldKey = { id: "k1", secret: Buffer.from("o".repeat(32)) };
const now = Date.parse("2026-12-12T12:00:00Z");
const nowS = now / 1000;

describe("IU-01 URL firmadas", () => {
  const verify = createSignatureVerifier([key, oldKey], 48 * 3600);
  const params = (exp: number, k = key, category: "characters" | "users" = "characters", id = ID) => ({
    exp: String(exp),
    kid: k.id,
    sig: sign(k, category, id, exp),
  });

  it("acepta una firma vigente", () => {
    expect(verify("characters", ID, params(nowS + 3600), now)).toBe(true);
  });

  it("acepta la clave anterior durante una rotación", () => {
    expect(verify("characters", ID, params(nowS + 3600, oldKey), now)).toBe(true);
  });

  it("rechaza una firma vencida", () => {
    expect(verify("characters", ID, params(nowS - 1), now)).toBe(false);
  });

  it("rechaza un vencimiento más lejano que el máximo, aunque la firma sea válida", () => {
    expect(verify("characters", ID, params(nowS + 49 * 3600), now)).toBe(false);
  });

  it("rechaza una firma de otra imagen o de otra categoría", () => {
    const other = "1b4e28ba-2fa1-41d2-883f-0016d3cca427";
    expect(verify("characters", ID, params(nowS + 3600, key, "characters", other), now)).toBe(false);
    expect(verify("characters", ID, params(nowS + 3600, key, "users"), now)).toBe(false);
  });

  it("rechaza un vencimiento alterado", () => {
    const p = params(nowS + 3600);
    expect(verify("characters", ID, { ...p, exp: String(nowS + 7200) }, now)).toBe(false);
  });

  it("rechaza una firma alterada, una clave desconocida y parámetros faltantes o mal formados", () => {
    const p = params(nowS + 3600);
    const flipped = (p.sig[0] === "A" ? "B" : "A") + p.sig.slice(1);
    expect(verify("characters", ID, { ...p, sig: flipped }, now)).toBe(false);
    expect(verify("characters", ID, { ...p, kid: "k9" }, now)).toBe(false);
    expect(verify("characters", ID, {}, now)).toBe(false);
    expect(verify("characters", ID, { ...p, exp: "1e10" }, now)).toBe(false);
    expect(verify("characters", ID, { ...p, sig: ["a", "b"] }, now)).toBe(false);
    expect(verify("characters", ID, { ...p, sig: p.sig + "A" }, now)).toBe(false);
  });
});

describe("IU-02 token de servicio", () => {
  const isAuthorized = createServiceAuthenticator(["a".repeat(32), "b".repeat(32)]);

  it("acepta el token actual y el anterior", () => {
    expect(isAuthorized(`Bearer ${"a".repeat(32)}`)).toBe(true);
    expect(isAuthorized(`Bearer ${"b".repeat(32)}`)).toBe(true);
  });

  it.each([undefined, "", "Bearer", `Bearer ${"c".repeat(32)}`, `Basic ${"a".repeat(32)}`, `Bearer  ${"a".repeat(32)}`, `bearer ${"a".repeat(32)}`])(
    "rechaza %j",
    (header) => {
      expect(isAuthorized(header)).toBe(false);
    },
  );
});

describe("IC-01 configuración", () => {
  const base = { IMAGE_SERVICE_TOKEN: "t".repeat(32), IMAGE_URL_SIGNING_KEYS: `k1:${"s".repeat(32)}` };

  it("arranca con lo mínimo y valores por defecto", () => {
    const c = loadConfig(base);
    expect(c.limits.maxUploadBytes).toBe(5 * 1024 * 1024);
    expect(c.variants.thumb.quality).toBe(75);
    expect(c.variants.standard).toMatchObject({ maxWidth: 1200, maxHeight: 1200, quality: 80 });
    expect(c.variants.large).toMatchObject({ maxWidth: 1920, maxHeight: 1920, quality: 80 });
    expect(c.host).toBe("127.0.0.1");
  });

  it.each([
    ["sin token", { IMAGE_SERVICE_TOKEN: "" }],
    ["token corto", { IMAGE_SERVICE_TOKEN: "corto" }],
    ["sin claves de firma", { IMAGE_URL_SIGNING_KEYS: "" }],
    ["clave sin kid", { IMAGE_URL_SIGNING_KEYS: "s".repeat(40) }],
    ["secreto corto", { IMAGE_URL_SIGNING_KEYS: "k1:corto" }],
    ["kid repetido", { IMAGE_URL_SIGNING_KEYS: `k1:${"a".repeat(32)},k1:${"b".repeat(32)}` }],
    ["número inválido", { MAX_UPLOAD_BYTES: "5MB" }],
    ["fuera de rango", { QUALITY_THUMB: "0" }],
    ["mínimo mayor que máximo", { MIN_DIMENSION: "900", MAX_DIMENSION: "800" }],
  ])("no arranca: %s", (_name, override) => {
    expect(() => loadConfig({ ...base, ...override })).toThrow(ConfigError);
  });
});

describe("IL-01 límite de trabajos", () => {
  it("con todos los lugares ocupados y la cola llena responde busy", async () => {
    const limiter = new JobLimiter(1, 1);
    let release!: () => void;
    const blocker = new Promise<void>((r) => (release = r));
    const first = limiter.run(() => blocker);
    const second = limiter.run(async () => "segundo");
    await expect(limiter.run(async () => "tercero")).rejects.toMatchObject({ code: "busy", status: 503 });
    expect(limiter.stats).toEqual({ running: 1, waiting: 1 });
    release();
    await first;
    expect(await second).toBe("segundo");
    expect(limiter.stats).toEqual({ running: 0, waiting: 0 });
  });

  it("un trabajo que falla libera su lugar", async () => {
    const limiter = new JobLimiter(1, 0);
    await expect(limiter.run(async () => Promise.reject(new Error("x")))).rejects.toThrow("x");
    expect(await limiter.run(async () => 1)).toBe(1);
  });
});
