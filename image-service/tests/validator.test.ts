import { describe, expect, it } from "vitest";
import { AppError } from "../src/errors.js";
import { describeRejected, detectFormat, validateImage } from "../src/validators/imageValidator.js";
import * as f from "./helpers/fixtures.js";
import { tempDir, testConfig } from "./helpers/testApp.js";

const limits = testConfig(await tempDir()).limits;

async function rejection(buf: Buffer): Promise<AppError> {
  try {
    await validateImage(buf, limits);
  } catch (e) {
    if (e instanceof AppError) return e;
    throw e;
  }
  throw new Error("Se esperaba un rechazo");
}

describe("IV-01 formatos permitidos", () => {
  it.each([
    ["jpeg", f.jpeg],
    ["png", f.png],
    ["webp", f.webp],
  ] as const)("acepta %s", async (format, make) => {
    const result = await validateImage(await make(800, 600), limits);
    expect(result).toMatchObject({ format, width: 800, height: 600 });
  });

  it("detecta transparencia", async () => {
    expect((await validateImage(await f.pngWithTransparency(), limits)).hasAlpha).toBe(true);
  });
});

describe("IV-02 formatos prohibidos (por contenido, no por extensión)", () => {
  it.each([
    ["SVG con declaración XML", f.svg, "svg"],
    ["SVG sin declaración (como si fuera un .png renombrado)", f.svgNoXmlDecl, "svg"],
    ["HTML (como si fuera un .jpg renombrado)", f.html, "html"],
    ["PDF", f.pdf, "pdf"],
    ["ZIP", f.zip, "zip"],
    ["ejecutable de Windows", f.exe, "exe"],
    ["ejecutable ELF", f.elf, "elf"],
    ["GIF", f.gif, "gif"],
  ])("rechaza %s", async (_name, buf, kind) => {
    const err = await rejection(buf);
    expect(err.code).toBe("unsupported_format");
    expect(err.status).toBe(415);
    expect(describeRejected(buf)).toBe(kind);
  });

  it("el SVG no llega a sharp: lo frena la firma binaria", () => {
    expect(detectFormat(f.svg)).toBeNull();
    expect(detectFormat(f.svgNoXmlDecl)).toBeNull();
  });

  it("rechaza un WebP animado", async () => {
    expect((await rejection(await f.animatedWebp())).code).toBe("unsupported_format");
  });
});

describe("IV-03 archivos vacíos, corruptos y falsificados", () => {
  it("vacío", async () => {
    expect((await rejection(Buffer.alloc(0))).code).toBe("file_empty");
  });

  it("firma de JPEG seguida de basura", async () => {
    expect((await rejection(f.fakeJpeg)).code).toBe("corrupt_image");
  });

  it("solo la firma, sin nada más", async () => {
    expect((await rejection(Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]))).code).toBe("corrupt_image");
  });
});

describe("IV-04 tamaño y dimensiones", () => {
  it("más grande que el límite de bytes", async () => {
    const big = Buffer.concat([await f.png(32, 32), Buffer.alloc(limits.maxUploadBytes)]);
    expect((await rejection(big)).code).toBe("file_too_large");
  });

  it("demasiado chica", async () => {
    expect((await rejection(await f.png(10, 10))).code).toBe("invalid_dimensions");
  });

  it("bomba de descompresión: la cabecera declara 20 000 × 20 000 en pocos bytes", async () => {
    const bomb = await f.pngClaiming(20_000, 20_000);
    expect(bomb.length).toBeLessThan(1000);
    expect((await rejection(bomb)).code).toBe("invalid_dimensions");
  });

  it("dentro del ancho máximo pero con demasiados megapíxeles (7000 × 7000 = 49 MP)", async () => {
    expect((await rejection(await f.pngClaiming(7000, 7000))).code).toBe("invalid_dimensions");
  });

  it("proporción desmedida (4000 × 100)", async () => {
    expect((await rejection(await f.png(4000, 100))).code).toBe("invalid_dimensions");
  });

  it("los límites se leen de la cabecera, antes de decodificar", async () => {
    const started = performance.now();
    await rejection(await f.pngClaiming(8000, 8000));
    expect(performance.now() - started).toBeLessThan(500);
  });
});
