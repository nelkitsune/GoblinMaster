/** Genera `openapi.json` (la documentación de la API) sin levantar el servidor. */
import fs from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { buildApp } from "../app.js";
import { loadConfig } from "../config/env.js";

const dummy = "x".repeat(32);
const storage = await fs.mkdtemp(path.join(os.tmpdir(), "gm-openapi-"));
const config = loadConfig({
  NODE_ENV: "test",
  STORAGE_DIR: storage,
  IMAGE_SERVICE_TOKEN: dummy,
  IMAGE_URL_SIGNING_KEYS: `k1:${dummy}`,
});
const app = await buildApp(config);
await app.ready();
const out = path.resolve("openapi.json");
await fs.writeFile(out, JSON.stringify(app.swagger(), null, 2) + "\n");
await app.close();
await fs.rm(storage, { recursive: true, force: true });
console.log(`OpenAPI escrito en ${out}`);
