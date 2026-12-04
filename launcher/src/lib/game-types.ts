import type { AuthError } from "./auth-types";
import type { IssueCode } from "./extra-args";
import type { RecordError } from "./packs";
import type { PlayTarget } from "./targets";

/**
 * What the launcher's game backend sends. Every shape here is asserted, field by field, in
 * `src-tauri/tests/game_wire.rs`, so a rename on the Rust side fails a test instead of reaching the
 * window as `undefined`.
 */

export type GameStatus =
  | { readonly state: "idle" }
  /** Preparing the launch, or waiting for the client to say it is up. */
  | { readonly state: "starting" }
  | { readonly state: "running"; readonly pid: number; /** Seconds since the Unix epoch. */ readonly startedAt: number }
  | {
      readonly state: "exited";
      /** `null` when the process was ended by a signal. */
      readonly code: number | null;
      /** It ended on its own with an error. A game stopped from the launcher is not one. */
      readonly crashed: boolean;
      readonly ranSeconds: number;
    };

export type LogLevel = "debug" | "info" | "warn" | "error";
export type LogStream = "stdout" | "stderr" | "launcher";

export interface LogLine {
  /** Position in this launch's output, from 0. Lets a line that arrives twice be recognized. */
  readonly seq: number;
  readonly level: LogLevel;
  readonly stream: LogStream;
  readonly text: string;
}

export interface JavaRuntime {
  readonly path: string;
  readonly version: string;
  readonly major: number;
  readonly vendor: string | null;
}

export interface ProjectJar {
  readonly path: string;
  /** Seconds since the Unix epoch. */
  readonly builtAt: number;
  /** Source files newer than the jar; zero means it is up to date. */
  readonly newerSources: number;
  readonly newestSource: string | null;
}

export type GameError =
  | { readonly kind: "javaNotFound"; readonly major: number }
  | { readonly kind: "downloadFailed"; readonly url: string; readonly message: string }
  | { readonly kind: "downloadCorrupt"; readonly file: string }
  | { readonly kind: "versionMetadata"; readonly message: string }
  | { readonly kind: "diskSpace"; readonly neededMb: number; readonly freeMb: number }
  /** The player stopped the download. */
  | { readonly kind: "installCancelled" }
  | { readonly kind: "projectJarMissing"; readonly libsDir: string }
  /** The published client could not be downloaded, and none was downloaded before. */
  | { readonly kind: "clientUnavailable"; readonly message: string }
  | { readonly kind: "classpathListMissing"; readonly path: string }
  | { readonly kind: "filesMissing"; readonly what: string; readonly path: string }
  | { readonly kind: "invalidJvmArgs"; readonly arg: string | null; readonly code: IssueCode }
  | { readonly kind: "memoryOutOfRange"; readonly gb: number }
  | { readonly kind: "invalidSession"; readonly field: string }
  | { readonly kind: "session"; readonly error: AuthError }
  | { readonly kind: "alreadyRunning" }
  | { readonly kind: "importInProgress" }
  | { readonly kind: "instance"; readonly message: string }
  | { readonly kind: "spawn"; readonly message: string }
  /** The isolated launch could not be set up; the game was not started without isolation instead. */
  | { readonly kind: "isolation"; readonly step: string; readonly message: string }
  /** The chosen modpack is not there to be played. */
  | { readonly kind: "modpackUnavailable"; readonly problem: RecordError };

export type GameErrorKind = GameError["kind"];

/** A `GameError`, or what an IPC failure looks like when the backend did not produce one. */
export type GameFailure = GameError | { readonly kind: "unknown"; readonly message: string };

/** How far the download that precedes a launch has got. */
export interface InstallProgress {
  readonly doneBytes: number;
  readonly totalBytes: number;
}

/** What a launch would find right now. `problems` is everything that would stop it. */
export interface Readiness {
  readonly target: PlayTarget;
  /** The Minecraft this choice downloads; `null` for the local build and a modpack that is not there. */
  readonly minecraft: string | null;
  /** The major version this target runs on; 0 for a modpack that is not there. */
  readonly javaMajor: number;
  /** Whether a downloaded version is all there; `null` for the local client build. */
  readonly installed: boolean | null;
  readonly java: JavaRuntime | null;
  readonly jar: ProjectJar | null;
  readonly problems: readonly GameError[];
  readonly instanceDir: string;
}
