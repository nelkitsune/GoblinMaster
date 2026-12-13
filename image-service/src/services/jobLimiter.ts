/**
 * Limita cuántas imágenes se procesan a la vez y cuántas esperan. Procesar es lo que consume
 * memoria y CPU: con la cola llena se responde 503 enseguida en lugar de acumular pedidos
 * hasta quedarse sin memoria.
 */
import { AppError } from "../errors.js";

export class JobLimiter {
  private running = 0;
  private readonly waiting: Array<() => void> = [];

  constructor(
    private readonly maxConcurrent: number,
    private readonly maxQueued: number,
  ) {}

  async run<T>(job: () => Promise<T>): Promise<T> {
    if (this.running >= this.maxConcurrent) {
      if (this.waiting.length >= this.maxQueued) throw new AppError("busy", "Demasiadas imágenes en proceso");
      await new Promise<void>((resolve) => this.waiting.push(resolve));
    } else {
      this.running++;
    }
    try {
      return await job();
    } finally {
      const next = this.waiting.shift();
      // El lugar pasa directo al siguiente: `running` no baja y vuelve a subir.
      if (next) next();
      else this.running--;
    }
  }

  get stats() {
    return { running: this.running, waiting: this.waiting.length };
  }
}
