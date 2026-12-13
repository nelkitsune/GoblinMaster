/**
 * Autenticación de Spring ante el servicio: `Authorization: Bearer <token>`.
 *
 * Se comparan los SHA-256 del token recibido y de cada token aceptado con `timingSafeEqual`:
 * el tiempo de respuesta no revela cuántos caracteres coinciden, y los dos buffers miden
 * siempre lo mismo. Se aceptan el token actual y, durante una rotación, el anterior.
 *
 * Esto autentica al servicio que llama, no al usuario: los permisos los decide Spring.
 */
import { createHash, timingSafeEqual } from "node:crypto";

const sha256 = (s: string) => createHash("sha256").update(s, "utf8").digest();

export function createServiceAuthenticator(tokens: readonly string[]) {
  const accepted = tokens.map(sha256);
  return function isAuthorized(header: string | undefined): boolean {
    if (!header) return false;
    const match = /^Bearer ([\x21-\x7e]+)$/.exec(header);
    if (!match?.[1]) return false;
    const received = sha256(match[1]);
    // Sin cortocircuito: se comparan todos, así el tiempo no depende de cuál coincide.
    let ok = false;
    for (const token of accepted) ok = timingSafeEqual(received, token) || ok;
    return ok;
  };
}
