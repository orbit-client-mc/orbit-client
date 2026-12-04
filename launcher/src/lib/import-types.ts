/** What the launcher's import backend sends and accepts (`src-tauri/src/import`). */

export type LauncherKind =
  | "vanilla"
  | "prism"
  | "multiMc"
  | "polyMc"
  | "curseForge"
  | "modrinth"
  | "lunar"
  | "feather"
  | "badlion";

export interface PackInfo {
  /** The exact file name; the selection sends it back. */
  readonly name: string;
  readonly bytes: number;
  /** The game folder already has one with this name. */
  readonly installed: boolean;
}

export interface ImportSource {
  /** What the selection names the source by; the window never sends a path. */
  readonly id: string;
  readonly kind: LauncherKind;
  readonly name: string;
  readonly folder: string;
  /** Other clients that play with this folder. */
  readonly usedBy: readonly LauncherKind[];
  /** Whether its settings are in the 1.8 format, so controls and options can be taken. */
  readonly hasSettings: boolean;
  readonly servers: number;
  readonly resourcePacks: readonly PackInfo[];
}

export interface ImportScan {
  readonly sources: readonly ImportSource[];
  /** Installed, but with nothing a 1.8 game can take. */
  readonly withoutFiles: readonly LauncherKind[];
}

export interface ImportSelection {
  readonly controls: boolean;
  readonly options: boolean;
  readonly servers: boolean;
  readonly resourcePacks: readonly string[];
}

export interface ImportReport {
  readonly controlsImported: boolean;
  readonly optionsImported: boolean;
  readonly selectedPacksApplied: boolean;
  readonly serversAdded: number;
  readonly packsCopied: number;
  readonly packsSkipped: number;
  readonly backupDir: string | null;
}

export type ImportError =
  | { readonly kind: "nothingSelected" }
  | { readonly kind: "sourceNotFound" }
  | { readonly kind: "packNotFound"; readonly name: string }
  | { readonly kind: "settingsUnavailable" }
  | { readonly kind: "invalidServers"; readonly which: "source" | "instance" }
  | { readonly kind: "gameRunning" }
  | { readonly kind: "busy" }
  | { readonly kind: "io"; readonly message: string };

export type ImportFailure = ImportError | { readonly kind: "unknown"; readonly message: string };
