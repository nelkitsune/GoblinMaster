/**
 * Errores con código estable. Spring traduce el `code` a un mensaje para el usuario; el
 * `message` es solo para el log y nunca incluye rutas, contenidos ni detalles internos.
 */
export type ErrorCode =
  | "unauthorized"
  | "not_found"
  | "invalid_request"
  | "unsupported_media_type"
  | "unsupported_format"
  | "file_empty"
  | "file_too_large"
  | "invalid_dimensions"
  | "corrupt_image"
  | "conflict"
  | "busy"
  | "timeout"
  | "rate_limited"
  | "internal";

const STATUS: Record<ErrorCode, number> = {
  unauthorized: 401,
  not_found: 404,
  invalid_request: 400,
  unsupported_media_type: 415,
  unsupported_format: 415,
  file_empty: 400,
  file_too_large: 413,
  invalid_dimensions: 422,
  corrupt_image: 422,
  conflict: 409,
  busy: 503,
  timeout: 503,
  rate_limited: 429,
  internal: 500,
};

export class AppError extends Error {
  readonly status: number;
  constructor(
    readonly code: ErrorCode,
    message: string,
  ) {
    super(message);
    this.status = STATUS[code];
  }
}

export const errorBody = (code: ErrorCode, message: string) => ({ error: { code, message } });
