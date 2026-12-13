import sharp from "sharp";
import { describe, expect, it } from "vitest";
import { processImage } from "../src/processors/imageProcessor.js";
import * as f from "./helpers/fixtures.js";
import { tempDir, testConfig } from "./helpers/testApp.js";

const config = testConfig(await tempDir());

const dims = (v: { width: number; height: number }) => [v.width, v.height];

describe("IP-01 variantes", () => {
  it("horizontal 4000 × 2000: cada variante dentro de su caja, sin deformar", async () => {
    const { variants } = await processImage(await f.jpeg(4000, 2000), config);
    expect(dims(variants.thumb)).toEqual([300, 150]);
    expect(dims(variants.standard)).toEqual([1200, 600]);
    expect(dims(variants.large)).toEqual([1920, 960]);
  });

  it("vertical 1000 × 3000: la limita el alto, y large llega a 1920 (lado mayor)", async () => {
    const { variants } = await processImage(await f.jpeg(1000, 3000), config);
    expect(dims(variants.thumb)).toEqual([100, 300]);
    expect(dims(variants.standard)).toEqual([400, 1200]);
    expect(dims(variants.large)).toEqual([640, 1920]);
  });

  it("IP-06 large nunca queda más chica que standard (retratos, cuadradas y apaisadas)", async () => {
    for (const [w, h] of [[900, 1600], [1600, 1600], [3000, 4000], [4000, 1500]] as const) {
      const { variants } = await processImage(await f.jpeg(w, h), config);
      expect(variants.large.width).toBeGreaterThanOrEqual(variants.standard.width);
      expect(variants.large.height).toBeGreaterThanOrEqual(variants.standard.height);
    }
  });

  it("no agranda una imagen chica", async () => {
    const { variants } = await processImage(await f.png(120, 80), config);
    for (const v of Object.values(variants)) expect(dims(v)).toEqual([120, 80]);
  });

  it("IP-07 si la imagen entra en standard, large reutiliza standard en vez de codificarse otra vez", async () => {
    const small = await processImage(await f.jpeg(1000, 206), config);
    expect(small.variants.large.sameAs).toBe("standard");
    expect(small.variants.large.data).toBe(small.variants.standard.data);
    expect(dims(small.variants.large)).toEqual([1000, 206]);

    const big = await processImage(await f.jpeg(1600, 900), config);
    expect(big.variants.large.sameAs).toBeUndefined();
    expect(dims(big.variants.large)).toEqual([1600, 900]);
    expect(dims(big.variants.standard)).toEqual([1200, 675]);
  });

  it("IP-08 con calidades distintas en standard y large no se reutiliza", async () => {
    const other = { ...config, variants: { ...config.variants, large: { ...config.variants.large, quality: 90 } } };
    const { variants } = await processImage(await f.jpeg(800, 600), other);
    expect(variants.large.sameAs).toBeUndefined();
    expect(variants.large.data).not.toBe(variants.standard.data);
  });

  it("todas las variantes son WebP, y bytes coincide con el archivo", async () => {
    const { variants } = await processImage(await f.jpeg(), config);
    for (const v of Object.values(variants)) {
      expect((await sharp(v.data).metadata()).format).toBe("webp");
      expect(v.bytes).toBe(v.data.length);
    }
  });

  it("reduce el tamaño de una foto", async () => {
    const original = await f.jpeg(2400, 1600);
    const { variants } = await processImage(original, config);
    expect(variants.standard.bytes).toBeLessThan(original.length);
    expect(variants.thumb.bytes).toBeLessThan(variants.standard.bytes);
  });
});

describe("IP-02 transparencia", () => {
  it("conserva el canal alfa: el hueco sigue transparente y el resto semitransparente", async () => {
    const { variants } = await processImage(await f.pngWithTransparency(400, 400), config);
    const { data, info } = await sharp(variants.standard.data).raw().toBuffer({ resolveWithObject: true });
    expect(info.channels).toBe(4);
    const alphaAt = (x: number, y: number) => data[(y * info.width + x) * 4 + 3];
    expect(alphaAt(10, 10)).toBe(0);
    expect(alphaAt(300, 300)).toBeGreaterThan(100);
    expect(alphaAt(300, 300)).toBeLessThan(160);
  });

  it("una imagen sin alfa no gana un fondo ni un canal extra", async () => {
    const { variants } = await processImage(await f.jpeg(), config);
    expect((await sharp(variants.standard.data).metadata()).hasAlpha).toBe(false);
  });
});

describe("IP-03 metadatos", () => {
  it("elimina EXIF y GPS", async () => {
    const input = await f.jpegWithGps();
    expect((await sharp(input).metadata()).exif).toBeDefined();
    const { variants } = await processImage(input, config);
    for (const v of Object.values(variants)) {
      const meta = await sharp(v.data).metadata();
      expect(meta.exif).toBeUndefined();
      expect(meta.xmp).toBeUndefined();
      expect(meta.icc).toBeUndefined();
      expect(v.data.includes(Buffer.from("CamaraDePrueba"))).toBe(false);
    }
  });

  it("aplica la orientación EXIF antes de descartarla", async () => {
    const { variants } = await processImage(await f.jpegRotated(), config);
    expect(dims(variants.standard)).toEqual([200, 400]);
    expect((await sharp(variants.standard.data).metadata()).orientation).toBeUndefined();
  });
});

describe("IP-04 errores", () => {
  it("una imagen cortada da corrupt_image, sin tirar el proceso", async () => {
    await expect(processImage(await f.truncatedPng(), config)).rejects.toMatchObject({ code: "corrupt_image" });
  });

  it("una cabecera que promete más píxeles que el límite no se decodifica", async () => {
    await expect(processImage(await f.pngClaiming(9000, 9000), config)).rejects.toMatchObject({
      code: "corrupt_image",
    });
  });
});
