import { defineConfig } from "vitest/config";

export default defineConfig({
  test: {
    include: ["tests/**/*.test.ts"],
    environment: "node",
    // sharp procesa imágenes de varios megapíxeles en algunos casos.
    testTimeout: 30_000,
    coverage: { include: ["src/**/*.ts"], exclude: ["src/scripts/**", "src/server.ts"] },
  },
});
