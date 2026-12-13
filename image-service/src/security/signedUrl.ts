/**
 * URLs firmadas para las imágenes privadas (personajes).
 *
 * Spring arma la URL al responder, solo para quien puede ver la entidad:
 *   /media/{category}/{id}/{variant}?exp=<epoch s>&kid=<clave>&sig=<firma>
 * firma = base64url(HMAC-SHA256(secreto, "{category}/{id}:{exp}")).
 *
 * La variante no entra en la firma: el front elige el tamaño sin pedir otra URL. El
 * vencimiento sí: una URL firmada nunca es permanente, y una con un vencimiento más lejano que
 * `maxTtlSeconds` se rechaza aunque la firma sea válida.
 */
import { createHmac, timingSafeEqual } from "node:crypto";
import type { SigningKey } from "../config/env.js";
import type { Category } from "../types/images.js";

export function signaturePayload(category: Category, id: string, exp: number): string {
  return `${category}/${id}:${exp}`;
}

export function sign(key: SigningKey, category: Category, id: string, exp: number): string {
  return createHmac("sha256", key.secret).update(signaturePayload(category, id, exp), "utf8").digest("base64url");
}

export interface SignatureParams {
  exp?: unknown;
  kid?: unknown;
  sig?: unknown;
}

export function createSignatureVerifier(keys: readonly SigningKey[], maxTtlSeconds: number) {
  const byId = new Map(keys.map((k) => [k.id, k]));
  return function verify(category: Category, id: string, params: SignatureParams, nowMs = Date.now()): boolean {
    const { exp, kid, sig } = params;
    if (typeof exp !== "string" || !/^\d{1,12}$/.test(exp)) return false;
    if (typeof kid !== "string" || typeof sig !== "string" || !/^[A-Za-z0-9_-]{43}$/.test(sig)) return false;
    const key = byId.get(kid);
    if (!key) return false;

    const expSeconds = Number(exp);
    const now = Math.floor(nowMs / 1000);
    if (expSeconds <= now || expSeconds - now > maxTtlSeconds) return false;

    const expected = Buffer.from(sign(key, category, id, expSeconds), "base64url");
    const received = Buffer.from(sig, "base64url");
    return received.length === expected.length && timingSafeEqual(received, expected);
  };
}
