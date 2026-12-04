import {
  CUSTOM_ARG_EXPLANATION,
  DNS_EXPORT,
  DNS_EXPORT_EXPLANATION,
  GC_ARG_EXPLANATIONS,
  HEAP_MAX_EXPLANATION,
  HEAP_START_EXPLANATION,
  TUNING_FLAGS,
} from "@/data/jvm-docs";
import { hasBlockingIssue, parseExtraArgs } from "./extra-args";
import type { GcPreset, JvmSettings } from "./types";

export const GC_LABEL: Readonly<Record<GcPreset, string>> = {
  zgc: "ZGC generacional",
  g1: "G1 ajustado",
  default: "Por defecto de Java",
};

export const GC_SHORT_LABEL: Readonly<Record<GcPreset, string>> = {
  zgc: "ZGC",
  g1: "G1",
  default: "Java",
};

/** The range of the memory slider. */
export const MIN_MEMORY_GB = 1;
export const MAX_MEMORY_GB = 16;

/** The profile the client was measured with (build.gradle.kts): ZGC and a fixed 3 GB heap. */
export const RECOMMENDED_JVM: JvmSettings = {
  memoryGb: 3,
  gc: "zgc",
  alwaysPreTouch: true,
  disableExplicitGc: true,
  bigCodeCache: true,
  extraArgs: "",
};

/** True when every setting is the recommended one (and there are no extra arguments). */
export function isRecommended(settings: JvmSettings): boolean {
  return (
    settings.memoryGb === RECOMMENDED_JVM.memoryGb &&
    settings.gc === RECOMMENDED_JVM.gc &&
    settings.alwaysPreTouch === RECOMMENDED_JVM.alwaysPreTouch &&
    settings.disableExplicitGc === RECOMMENDED_JVM.disableExplicitGc &&
    settings.bigCodeCache === RECOMMENDED_JVM.bigCodeCache &&
    settings.extraArgs.trim() === RECOMMENDED_JVM.extraArgs
  );
}

export type ArgSource = "required" | "memory" | "tuning" | "collector" | "custom";

export interface ResolvedArg {
  readonly arg: string;
  readonly source: ArgSource;
  readonly explanation: string;
  /** A locked argument cannot be switched off from the launcher. */
  readonly locked: boolean;
}

const GC_ARGS: Readonly<Record<GcPreset, readonly string[]>> = {
  zgc: ["-XX:+UseZGC", "-XX:+ZGenerational"],
  // 4 MiB regions keep chunk packets (up to ~2 MiB) out of the humongous path.
  g1: ["-XX:+UseG1GC", "-XX:MaxGCPauseMillis=15", "-XX:G1HeapRegionSize=4M", "-XX:+ParallelRefProcEnabled"],
  default: [],
};

/**
 * The JVM arguments for a profile, each with where it comes from and what it does, in the order the
 * dev run uses (build.gradle.kts): required export, fixed heap, tuning flags, collector, then the
 * player's own arguments.
 */
export function resolveJvmArgs(settings: JvmSettings): readonly ResolvedArg[] {
  const required: ResolvedArg = {
    arg: DNS_EXPORT,
    source: "required",
    explanation: DNS_EXPORT_EXPLANATION,
    locked: true,
  };
  const heap: ResolvedArg[] = [
    { arg: `-Xms${settings.memoryGb}G`, source: "memory", explanation: HEAP_START_EXPLANATION, locked: false },
    { arg: `-Xmx${settings.memoryGb}G`, source: "memory", explanation: HEAP_MAX_EXPLANATION, locked: false },
  ];
  const tuning: ResolvedArg[] = TUNING_FLAGS.filter((flag) => settings[flag.key]).map((flag) => ({
    arg: flag.flag,
    source: "tuning",
    explanation: flag.explanation,
    locked: false,
  }));
  const collector: ResolvedArg[] = GC_ARGS[settings.gc].map((arg) => ({
    arg,
    source: "collector",
    explanation: GC_ARG_EXPLANATIONS[arg] ?? "",
    locked: false,
  }));
  // Fail closed: while the text has an error none of it reaches a command line, not even the preview.
  const parsed = parseExtraArgs(settings.extraArgs, settings.gc);
  const custom: ResolvedArg[] = hasBlockingIssue(parsed)
    ? []
    : parsed.args.map((arg) => ({
        arg,
        source: "custom",
        explanation: CUSTOM_ARG_EXPLANATION,
        locked: false,
      }));
  return [required, ...heap, ...tuning, ...collector, ...custom];
}

export function jvmArgs(settings: JvmSettings): readonly string[] {
  return resolveJvmArgs(settings).map((entry) => entry.arg);
}
