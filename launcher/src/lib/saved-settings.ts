import { MAX_MEMORY_GB, MIN_MEMORY_GB, RECOMMENDED_JVM } from "./jvm";
import { DEFAULT_TARGET, isPlayTarget, type PlayTarget } from "./targets";
import type { JvmSettings } from "./types";

/** What the launcher keeps between runs. */
export interface SavedSettings {
  /** Absent until the player changes a Java setting. */
  readonly jvm?: JvmSettings;
  /** Absent until the player picks what to play. */
  readonly target?: PlayTarget;
  /** Absent until the player turns isolating the game on or off. */
  readonly isolateGame?: boolean;
}

export const NOTHING_SAVED: SavedSettings = {};

export function startingTarget(saved: SavedSettings): PlayTarget {
  return isPlayTarget(saved.target) ? saved.target : DEFAULT_TARGET;
}

/**
 * The Java settings to start with: the saved ones, or the recommended ones. A heap the slider cannot show
 * (the file allows more) is brought into its range.
 */
export function startingJvm(saved: SavedSettings): JvmSettings {
  const jvm = saved.jvm;
  if (jvm === undefined) return RECOMMENDED_JVM;
  return { ...jvm, memoryGb: Math.min(MAX_MEMORY_GB, Math.max(MIN_MEMORY_GB, jvm.memoryGb)) };
}
