/** Arma la app con una carpeta temporal propia y secretos de prueba. */
import fs from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { buildApp } from "../../src/app.js";
import { loadConfig, type Config } from "../../src/config/env.js";
import { sign } from "../../src/security/signedUrl.js";
import type { Category } from "../../src/types/images.js";

export const TOKEN = "token-de-servicio-de-prueba-0123456789abcdef";
export const PREVIOUS_TOKEN = "token-anterior-de-prueba-0123456789abcdefgh";
export const SIGNING_SECRET = "clave-de-firma-de-prueba-0123456789abcdef";
export const OLD_SIGNING_SECRET = "clave-de-firma-anterior-0123456789abcdefgh";

export async function tempDir(): Promise<string> {
  return fs.mkdtemp(path.join(os.tmpdir(), "gm-images-test-"));
}

export function testConfig(storageDir: string, overrides: Record<string, string> = {}): Config {
  return loadConfig({
    NODE_ENV: "test",
    STORAGE_DIR: storageDir,
    IMAGE_SERVICE_TOKEN: TOKEN,
    IMAGE_SERVICE_TOKEN_PREVIOUS: PREVIOUS_TOKEN,
    IMAGE_URL_SIGNING_KEYS: `k2:${SIGNING_SECRET},k1:${OLD_SIGNING_SECRET}`,
    ...overrides,
  });
}

export async function testApp(overrides: Record<string, string> = {}, storageDir?: string) {
  const dir = storageDir ?? (await tempDir());
  const config = testConfig(dir, overrides);
  const app = await buildApp(config);
  await app.ready();
  return { app, config, dir };
}

export const auth = (token = TOKEN) => ({ authorization: `Bearer ${token}` });

export const upload = (body: Buffer) => ({
  headers: { ...auth(), "content-type": "application/octet-stream" },
  payload: body,
});

/** Query de una URL firmada que vence en `ttlSeconds`. */
export function signedQuery(category: Category, id: string, ttlSeconds = 3600, kid = "k2", secret = SIGNING_SECRET) {
  const exp = Math.floor(Date.now() / 1000) + ttlSeconds;
  const sig = sign({ id: kid, secret: Buffer.from(secret) }, category, id, exp);
  return `exp=${exp}&kid=${kid}&sig=${sig}`;
}
