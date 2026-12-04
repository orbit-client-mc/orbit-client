/** `default` leaves the choice to the JVM and adds none of the client's collector tuning. */
export type GcPreset = "zgc" | "g1" | "default";

/** Everything the player can change about how the JVM is started. */
export interface JvmSettings {
  /** The heap, fixed: `-Xms` and `-Xmx` get the same value. */
  readonly memoryGb: number;
  readonly gc: GcPreset;
  readonly alwaysPreTouch: boolean;
  readonly disableExplicitGc: boolean;
  readonly bigCodeCache: boolean;
  /** Raw text the player typed; parsed and validated by `parseExtraArgs`. */
  readonly extraArgs: string;
}
