/** Punto de entrada: carga la configuración, arranca y se cierra ordenado con SIGTERM/SIGINT. */
import { buildApp } from "./app.js";
import { ConfigError, loadConfig } from "./config/env.js";

async function main() {
  let config;
  try {
    config = loadConfig();
  } catch (e) {
    if (e instanceof ConfigError) {
      console.error(`Configuración inválida: ${e.message}`);
      process.exit(1);
    }
    throw e;
  }

  const app = await buildApp(config);
  const shutdown = async (signal: string) => {
    app.log.info(`${signal}: cerrando`);
    await app.close();
    process.exit(0);
  };
  process.on("SIGTERM", () => void shutdown("SIGTERM"));
  process.on("SIGINT", () => void shutdown("SIGINT"));

  await app.listen({ host: config.host, port: config.port });
}

main().catch((e: unknown) => {
  console.error(e);
  process.exit(1);
});
