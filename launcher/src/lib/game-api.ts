import { invoke, isTauri } from "@tauri-apps/api/core";
import { listen } from "@tauri-apps/api/event";
import type { GameStatus, InstallProgress, LogLine, Readiness } from "./game-types";
import type { PlayTarget } from "./targets";
import type { JvmSettings } from "./types";

/**
 * The launcher's game backend. Every method rejects with the backend's serialized `GameError` (or a
 * string for an IPC failure); callers normalize with `toGameError`. It never carries a token: the
 * account is named by UUID and the backend fetches the session itself.
 */
export interface GameApi {
  /** What launching `target` would find right now: Java, its files and anything that would stop it. */
  readiness(target: PlayTarget): Promise<Readiness>;
  status(): Promise<GameStatus>;
  /** The lines kept from the current or last launch. */
  logs(): Promise<LogLine[]>;
  /** Resolves once the game process has started; progress arrives through the `on*` listeners. */
  launch(uuid: string, target: PlayTarget, jvm: JvmSettings): Promise<void>;
  /** Cancels a download or stops the game. Whether there was either. */
  stop(): Promise<boolean>;
  /** Each listener resolves to a function that stops listening. */
  onStatus(handler: (status: GameStatus) => void): Promise<() => void>;
  onLogs(handler: (lines: readonly LogLine[]) => void): Promise<() => void>;
  onProgress(handler: (progress: InstallProgress) => void): Promise<() => void>;
}

const STATE_EVENT = "game:state";
const LOG_EVENT = "game:log";
const PROGRESS_EVENT = "game:progress";

export const tauriGameApi: GameApi = {
  readiness: (target) => invoke<Readiness>("game_readiness", { target }),
  status: () => invoke<GameStatus>("game_status"),
  logs: () => invoke<LogLine[]>("game_logs"),
  launch: (uuid, target, jvm) => invoke<void>("game_launch", { uuid, target, jvm }),
  stop: () => invoke<boolean>("game_stop"),
  onStatus: (handler) => listen<GameStatus>(STATE_EVENT, (event) => handler(event.payload)),
  onLogs: (handler) => listen<LogLine[]>(LOG_EVENT, (event) => handler(event.payload)),
  onProgress: (handler) => listen<InstallProgress>(PROGRESS_EVENT, (event) => handler(event.payload)),
};

/**
 * The real backend inside the app. In `pnpm dev` opened in a plain browser there is no backend, so a
 * scripted fake stands in (never part of a production build).
 */
export async function resolveGameApi(): Promise<GameApi> {
  if (import.meta.env.DEV && !isTauri()) {
    const { createFakeGameApi } = await import("./game-api.fake");
    return createFakeGameApi(new URLSearchParams(window.location.search));
  }
  return tauriGameApi;
}
