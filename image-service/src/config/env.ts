/**
 * Configuración del servicio, leída de variables de entorno y validada al arrancar.
 * Un valor inválido o un secreto corto detienen el arranque: es mejor no levantar que levantar
 * con una configuración insegura.
 */
import path from "node:path";

export type LogLevel = "fatal" | "error" | "warn" | "info" | "debug" | "trace" | "silent";

export interface SigningKey {
  /** Identificador de la clave, viaja en la URL (`kid`) para poder rotar. */
  id: string;
  secret: Buffer;
}

export interface VariantSpec {
  maxWidth: number;
  maxHeight: number;
  quality: number;
}

export interface Config {
  env: "development" | "production" | "test";
  host: string;
  port: number;
  logLevel: LogLevel;
  /** true detrás de un proxy (Caddy): la IP del cliente sale de X-Forwarded-For. */
  trustProxy: boolean;
  storageDir: string;
  /** Tokens de servicio aceptados: el actual primero, el anterior durante una rotación. */
  serviceTokens: string[];
  /** Claves de firma de URL: la primera es la actual. */
  signingKeys: SigningKey[];
  /** Vigencia máxima aceptada de una URL firmada, en segundos. */
  maxSignedTtlSeconds: number;
  limits: {
    maxUploadBytes: number;
    minDimension: number;
    maxDimension: number;
    maxMegapixels: number;
    maxAspectRatio: number;
  };
  variants: {
    thumb: VariantSpec;
    standard: VariantSpec;
    large: VariantSpec;
  };
  processing: {
    maxConcurrentJobs: number;
    maxQueuedJobs: number;
    jobTimeoutSeconds: number;
  };
  rateLimit: {
    mediaPerMinute: number;
    internalPerMinute: number;
  };
}

type Env = Record<string, string | undefined>;

class ConfigError extends Error {}

function str(env: Env, key: string, fallback?: string): string {
  const v = env[key]?.trim();
  if (v) return v;
  if (fallback !== undefined) return fallback;
  throw new ConfigError(`Falta la variable ${key}`);
}

function int(env: Env, key: string, fallback: number, min: number, max: number): number {
  const raw = env[key]?.trim();
  if (!raw) return fallback;
  if (!/^\d+$/.test(raw)) throw new ConfigError(`${key} tiene que ser un entero`);
  const n = Number(raw);
  if (n < min || n > max) throw new ConfigError(`${key} tiene que estar entre ${min} y ${max}`);
  return n;
}

function bool(env: Env, key: string, fallback: boolean): boolean {
  const raw = env[key]?.trim().toLowerCase();
  if (!raw) return fallback;
  if (raw === "true" || raw === "1") return true;
  if (raw === "false" || raw === "0") return false;
  throw new ConfigError(`${key} tiene que ser true o false`);
}

const MIN_SECRET_LENGTH = 32;

function parseServiceTokens(env: Env): string[] {
  const tokens = [str(env, "IMAGE_SERVICE_TOKEN"), env.IMAGE_SERVICE_TOKEN_PREVIOUS?.trim()]
    .filter((t): t is string => !!t);
  for (const t of tokens) {
    if (t.length < MIN_SECRET_LENGTH) {
      throw new ConfigError(`Los tokens de servicio tienen que tener al menos ${MIN_SECRET_LENGTH} caracteres`);
    }
  }
  return tokens;
}

/** Formato: `kid:secreto[,kid:secreto]`. La primera es la actual. */
function parseSigningKeys(env: Env): SigningKey[] {
  const raw = str(env, "IMAGE_URL_SIGNING_KEYS");
  const keys = raw.split(",").map((part) => {
    const sep = part.indexOf(":");
    const id = sep > 0 ? part.slice(0, sep).trim() : "";
    const secret = sep > 0 ? part.slice(sep + 1).trim() : "";
    if (!/^[A-Za-z0-9_-]{1,16}$/.test(id)) {
      throw new ConfigError("IMAGE_URL_SIGNING_KEYS: cada clave va como kid:secreto (kid de 1 a 16 caracteres)");
    }
    if (secret.length < MIN_SECRET_LENGTH) {
      throw new ConfigError(`IMAGE_URL_SIGNING_KEYS: cada secreto tiene que tener al menos ${MIN_SECRET_LENGTH} caracteres`);
    }
    return { id, secret: Buffer.from(secret, "utf8") };
  });
  if (new Set(keys.map((k) => k.id)).size !== keys.length) {
    throw new ConfigError("IMAGE_URL_SIGNING_KEYS: los kid no se pueden repetir");
  }
  return keys;
}

export function loadConfig(env: Env = process.env): Config {
  const nodeEnv = str(env, "NODE_ENV", "development");
  if (nodeEnv !== "development" && nodeEnv !== "production" && nodeEnv !== "test") {
    throw new ConfigError("NODE_ENV tiene que ser development, production o test");
  }
  const logLevel = str(env, "LOG_LEVEL", nodeEnv === "test" ? "silent" : "info") as LogLevel;
  if (!["fatal", "error", "warn", "info", "debug", "trace", "silent"].includes(logLevel)) {
    throw new ConfigError("LOG_LEVEL no es válido");
  }

  const config: Config = {
    env: nodeEnv,
    host: str(env, "HOST", "127.0.0.1"),
    port: int(env, "PORT", 3100, 1, 65535),
    logLevel,
    trustProxy: bool(env, "TRUST_PROXY", false),
    storageDir: path.resolve(str(env, "STORAGE_DIR", "./data/images")),
    serviceTokens: parseServiceTokens(env),
    signingKeys: parseSigningKeys(env),
    maxSignedTtlSeconds: int(env, "MAX_SIGNED_TTL_SECONDS", 48 * 3600, 60, 7 * 24 * 3600),
    limits: {
      maxUploadBytes: int(env, "MAX_UPLOAD_BYTES", 5 * 1024 * 1024, 1024, 50 * 1024 * 1024),
      minDimension: int(env, "MIN_DIMENSION", 16, 1, 1000),
      maxDimension: int(env, "MAX_DIMENSION", 8000, 100, 20000),
      maxMegapixels: int(env, "MAX_MEGAPIXELS", 40, 1, 200),
      maxAspectRatio: int(env, "MAX_ASPECT_RATIO", 10, 1, 100),
    },
    variants: {
      thumb: { maxWidth: 300, maxHeight: 300, quality: int(env, "QUALITY_THUMB", 75, 1, 100) },
      // Calidad 80: medida en la Etapa 5 (docs/arquitectura.md, 6.4). La large va por lado
      // mayor, así un retrato nunca queda más chico que su standard.
      standard: { maxWidth: 1200, maxHeight: 1200, quality: int(env, "QUALITY_STANDARD", 80, 1, 100) },
      large: { maxWidth: 1920, maxHeight: 1920, quality: int(env, "QUALITY_LARGE", 80, 1, 100) },
    },
    processing: {
      maxConcurrentJobs: int(env, "MAX_CONCURRENT_JOBS", 2, 1, 32),
      maxQueuedJobs: int(env, "MAX_QUEUED_JOBS", 10, 0, 1000),
      jobTimeoutSeconds: int(env, "JOB_TIMEOUT_SECONDS", 20, 1, 300),
    },
    rateLimit: {
      mediaPerMinute: int(env, "RATE_LIMIT_MEDIA_PER_MINUTE", 600, 1, 1_000_000),
      internalPerMinute: int(env, "RATE_LIMIT_INTERNAL_PER_MINUTE", 300, 1, 1_000_000),
    },
  };

  if (config.limits.minDimension > config.limits.maxDimension) {
    throw new ConfigError("MIN_DIMENSION no puede ser mayor que MAX_DIMENSION");
  }
  return config;
}

export { ConfigError };
