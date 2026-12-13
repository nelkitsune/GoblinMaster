/**
 * Archivos de prueba generados en el momento (no hay binarios en el repo): imágenes válidas,
 * con transparencia, con EXIF/GPS, y archivos peligrosos o mal formados.
 */
import { crc32 } from "node:zlib";
import sharp from "sharp";

const solid = (width: number, height: number, alpha = false) =>
  sharp({
    create: {
      width,
      height,
      channels: alpha ? 4 : 3,
      background: alpha ? { r: 200, g: 40, b: 40, alpha: 0.5 } : { r: 40, g: 120, b: 200 },
    },
  });

/** Ruido determinista: una imagen "real" que no se comprime a casi nada. */
function noisy(width: number, height: number) {
  const data = Buffer.alloc(width * height * 3);
  let seed = 12345;
  for (let i = 0; i < data.length; i++) {
    seed = (seed * 1103515245 + 12345) & 0x7fffffff;
    data[i] = (seed >> 16) & 0xff;
  }
  return sharp(data, { raw: { width, height, channels: 3 } });
}

export const jpeg = (w = 800, h = 600) => noisy(w, h).jpeg({ quality: 90 }).toBuffer();
export const png = (w = 800, h = 600) => solid(w, h).png().toBuffer();
export const webp = (w = 800, h = 600) => solid(w, h).webp().toBuffer();

/** PNG con un cuadrado totalmente transparente arriba a la izquierda y el resto semitransparente. */
export async function pngWithTransparency(w = 400, h = 400): Promise<Buffer> {
  // Un cuadrado opaco con "dest-out" borra esa zona de la imagen de abajo.
  const punch = await sharp({
    create: { width: 100, height: 100, channels: 4, background: { r: 0, g: 0, b: 0, alpha: 1 } },
  })
    .png()
    .toBuffer();
  const base = await solid(w, h, true).png().toBuffer();
  return sharp(base)
    .composite([{ input: punch, left: 0, top: 0, blend: "dest-out" }])
    .png()
    .toBuffer();
}

/** JPEG con EXIF (cámara) y GPS. */
export const jpegWithGps = () =>
  noisy(640, 480)
    .jpeg()
    .withExif({
      IFD0: { Make: "CamaraDePrueba", Model: "Modelo X" },
      IFD3: { GPSLatitudeRef: "S", GPSLatitude: "34/1 36/1 0/1", GPSLongitudeRef: "W", GPSLongitude: "58/1 22/1 0/1" },
    })
    .toBuffer();

/** JPEG de 400×200 marcado con orientación 6 (rotar 90°): se ve como 200×400. */
export const jpegRotated = () => noisy(400, 200).jpeg().withMetadata({ orientation: 6 }).toBuffer();

/**
 * PNG con la cabecera (IHDR) cambiada para declarar otras dimensiones, con el CRC corregido.
 * Simula una bomba de descompresión: la cabecera promete millones de píxeles en pocos bytes.
 */
export async function pngClaiming(width: number, height: number): Promise<Buffer> {
  const buf = Buffer.from(await png(32, 32));
  // Firma (8) + largo (4) + "IHDR" (4) → datos del IHDR desde el byte 16.
  buf.writeUInt32BE(width, 16);
  buf.writeUInt32BE(height, 20);
  buf.writeUInt32BE(crc32(buf.subarray(12, 29)) >>> 0, 29);
  return buf;
}

export const svg = Buffer.from(
  '<?xml version="1.0"?><svg xmlns="http://www.w3.org/2000/svg" width="100" height="100"><script>alert(1)</script><rect width="100" height="100"/></svg>',
);
export const svgNoXmlDecl = Buffer.from('<svg xmlns="http://www.w3.org/2000/svg" onload="alert(1)"><rect/></svg>');
export const html = Buffer.from("<!DOCTYPE html><html><body><script>alert(1)</script></body></html>");
export const pdf = Buffer.from("%PDF-1.7\n1 0 obj\n<<>>\nendobj\n%%EOF");
export const zip = Buffer.from([0x50, 0x4b, 0x03, 0x04, 0x14, 0x00, 0x00, 0x00, 0x08, 0x00]);
export const exe = Buffer.concat([Buffer.from("MZ"), Buffer.alloc(200, 0x90)]);
export const elf = Buffer.concat([Buffer.from([0x7f, 0x45, 0x4c, 0x46, 0x02, 0x01, 0x01]), Buffer.alloc(100)]);
export const gif = Buffer.from(
  "R0lGODlhAQABAIAAAP///wAAACH5BAEAAAAALAAAAAABAAEAAAICRAEAOw==",
  "base64",
);

/** Empieza como JPEG y sigue con basura. */
export const fakeJpeg = Buffer.concat([Buffer.from([0xff, 0xd8, 0xff, 0xe0]), Buffer.alloc(500, 0x41)]);

/** PNG válido cortado a la mitad: la cabecera se lee, los píxeles no. */
export async function truncatedPng(): Promise<Buffer> {
  const full = await noisy(300, 300).png().toBuffer();
  return full.subarray(0, Math.floor(full.length / 2));
}

/** WebP animado de dos cuadros distintos (con cuadros iguales, el encoder los junta en uno). */
export async function animatedWebp(): Promise<Buffer> {
  const red = await sharp({ create: { width: 64, height: 64, channels: 3, background: "red" } }).png().toBuffer();
  const blue = await sharp({ create: { width: 64, height: 64, channels: 3, background: "blue" } }).png().toBuffer();
  return sharp([red, blue], { join: { animated: true } }).webp().toBuffer();
}
