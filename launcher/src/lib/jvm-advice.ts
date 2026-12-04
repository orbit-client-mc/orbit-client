import type { GcPreset } from "./types";

export type AdviceTone = "ok" | "info" | "warning";

export interface Advice {
  readonly tone: AdviceTone;
  readonly text: string;
}

/** Heap sizes the client was measured with: 3 GB under ZGC, 2 GB under G1. */
const MEASURED_GB: Readonly<Record<GcPreset, number | null>> = { zgc: 3, g1: 2, default: null };
const MIN_COMFORTABLE_GB = 2;
const MAX_USEFUL_GB = 8;

/** One honest sentence about the chosen memory: it never claims more than the project measured. */
export function memoryAdvice(gc: GcPreset, memoryGb: number, alwaysPreTouch: boolean): Advice {
  if (memoryGb < MIN_COMFORTABLE_GB) {
    return {
      tone: "warning",
      text: "Muy poca memoria. El cliente se midió con 2 GB (G1) y 3 GB (ZGC); por debajo, el juego puede quedarse sin memoria.",
    };
  }
  if (memoryGb > MAX_USEFUL_GB) {
    const extra = alwaysPreTouch
      ? " Con la pre-reserva activada, además alarga el arranque y le quita RAM al resto del sistema."
      : " Le quita RAM al resto del sistema.";
    return { tone: "warning", text: `Más memoria no suele dar más FPS.${extra}` };
  }
  if (MEASURED_GB[gc] === memoryGb) {
    return { tone: "ok", text: "Es el valor con el que se midió el cliente." };
  }
  if (gc === "zgc" && memoryGb < 3) {
    return { tone: "info", text: "ZGC se midió con 3 GB; con menos, el comportamiento no está medido." };
  }
  return { tone: "info", text: "Valor personalizado. Los valores medidos son 3 GB con ZGC y 2 GB con G1." };
}
