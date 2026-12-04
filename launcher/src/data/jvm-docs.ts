import type { GcPreset, JvmSettings } from "@/lib/types";

/**
 * Plain-language explanations for every Java setting the launcher controls. The numbers about the
 * collectors come from the measurements in the project's `build.gradle.kts` (30 s on Hypixel with two
 * world changes); nothing here claims more than that.
 */

export const DNS_EXPORT = "--add-exports=jdk.naming.dns/com.sun.jndi.dns=ALL-UNNAMED";

export const DNS_EXPORT_EXPLANATION =
  "Obligatorio. El cliente lo necesita para resolver las direcciones de los servidores; no se puede quitar.";

export const MEMORY_EXPLANATION =
  "Cuánta RAM reserva el juego. Es fija: se usa el mismo valor de inicio y de máximo (-Xms y -Xmx), así la memoria no cambia de tamaño mientras juegas.";

export const HEAP_START_EXPLANATION = "Memoria inicial. Igual que el máximo para que no cambie de tamaño durante la partida.";
export const HEAP_MAX_EXPLANATION = "Memoria máxima que puede usar el juego.";

export interface GcOption {
  readonly id: GcPreset;
  readonly title: string;
  readonly summary: string;
  readonly recommended?: boolean;
}

export const GC_INTRO =
  "Limpia la memoria que el juego ya no usa. Mientras trabaja puede pausar el juego un instante: es lo que se nota como un tirón.";

export const GC_OPTIONS: readonly GcOption[] = [
  {
    id: "zgc",
    title: "ZGC generacional",
    recommended: true,
    summary:
      "Pausas casi imperceptibles. En la medición del cliente (30 s con dos cambios de mundo en Hypixel) pausó 0,17 ms en total.",
  },
  {
    id: "g1",
    title: "G1 ajustado",
    summary:
      "El recolector clásico de Java con ajustes para 1.8.9. En la misma medición pausó 218 ms en total. Úsalo si ZGC te da problemas.",
  },
  {
    id: "default",
    title: "Por defecto de Java",
    summary: "Sin ajustes del cliente: Java elige su recolector. Sólo para pruebas.",
  },
];

/** The collector flag each preset selects; extra arguments may repeat it but not contradict it. */
export const PRESET_GC_FLAG: Readonly<Record<GcPreset, string | null>> = {
  zgc: "-XX:+UseZGC",
  g1: "-XX:+UseG1GC",
  default: null,
};

export const GC_ARG_EXPLANATIONS: Readonly<Record<string, string>> = {
  "-XX:+UseZGC": "Activa ZGC, un recolector de memoria de baja pausa.",
  "-XX:+ZGenerational": "Separa los objetos jóvenes de los viejos: ZGC trabaja menos y pausa menos.",
  "-XX:+UseG1GC": "Activa G1, el recolector clásico de Java.",
  "-XX:MaxGCPauseMillis=15": "Objetivo de pausa máxima de 15 ms para G1.",
  "-XX:G1HeapRegionSize=4M":
    "Regiones de 4 MB: los paquetes de chunks del servidor (hasta unos 2 MB) no se tratan como objetos gigantes.",
  "-XX:+ParallelRefProcEnabled": "Procesa las referencias en paralelo para acortar las pausas de G1.",
};

export type TuningKey = "alwaysPreTouch" | "disableExplicitGc" | "bigCodeCache";

export interface TuningFlag {
  readonly key: TuningKey & keyof JvmSettings;
  readonly flag: string;
  readonly title: string;
  readonly explanation: string;
}

export const TUNING_FLAGS: readonly TuningFlag[] = [
  {
    key: "alwaysPreTouch",
    flag: "-XX:+AlwaysPreTouch",
    title: "Pre-reservar la memoria",
    explanation:
      "Pide toda la RAM al sistema al arrancar, en vez de hacerlo poco a poco durante la partida. El juego tarda un poco más en abrir, pero evita tirones por pedir memoria.",
  },
  {
    key: "disableExplicitGc",
    flag: "-XX:+DisableExplicitGC",
    title: "Ignorar limpiezas forzadas",
    explanation:
      "Algunos mods piden una limpieza completa de memoria (System.gc()) que congela el juego. Con esto se ignoran esas peticiones; el recolector sigue limpiando por su cuenta.",
  },
  {
    key: "bigCodeCache",
    flag: "-XX:ReservedCodeCacheSize=512m",
    title: "Caché de código grande",
    explanation:
      "Reserva más espacio para el código que Java compila mientras juegas. Evita que se llene y que Java deje de optimizarlo.",
  },
];

export const EXTRA_ARGS_INTRO =
  "Para usuarios avanzados. Se añaden al final de la línea de comandos, un argumento por línea o separados por espacios. Solo pasan opciones de memoria, recolector y rendimiento de Java, y los -Dpvpclient.shaderpack y -Dpvpclient.gputimers de los shaders (el pack va en la carpeta shaderpacks de la instancia). No son las -P de Gradle.";

export const CUSTOM_ARG_EXPLANATION = "Argumento tuyo; se añade al final.";
