import { invoke, isTauri } from "@tauri-apps/api/core";
import type { IsolationStatus } from "./isolation";
import { NOTHING_SAVED, type SavedSettings } from "./saved-settings";
import type { PlayTarget } from "./targets";
import type { JvmSettings } from "./types";

/**
 * Where the launcher keeps what the player changed (`settings.json`). Every method rejects with the
 * backend's serialized `SettingsError`, or a string for an IPC failure.
 */
export interface SettingsApi {
  load(): Promise<SavedSettings>;
  saveJvm(jvm: JvmSettings): Promise<void>;
  saveTarget(target: PlayTarget): Promise<void>;
  /** Whether isolating the game can be turned on here, and whether that asks for the administrator. */
  isolationStatus(): Promise<IsolationStatus>;
  /**
   * Turns isolating the game on or off. Turning it on may show Windows' administrator prompt and waits
   * for the answer; it rejects with an `IsolationError` and then nothing was saved.
   */
  setIsolation(enabled: boolean): Promise<void>;
}

export interface LoadedSettings {
  readonly saved: SavedSettings;
  /** The saved settings could not be read. */
  readonly hasFailed: boolean;
}

export const tauriSettingsApi: SettingsApi = {
  load: () => invoke<SavedSettings>("settings_load"),
  saveJvm: (jvm) => invoke<void>("settings_save_jvm", { jvm }),
  saveTarget: (target) => invoke<void>("settings_save_target", { target }),
  isolationStatus: () => invoke<IsolationStatus>("isolation_status"),
  setIsolation: (enabled) => invoke<void>("isolation_set", { enabled }),
};

/** Read once, before the first screen: nothing is drawn, or saved, from settings that are still loading. */
export async function loadSettings(api: SettingsApi): Promise<LoadedSettings> {
  try {
    return { saved: await api.load(), hasFailed: false };
  } catch {
    // The screen says so; the player can still play with the starting settings.
    return { saved: NOTHING_SAVED, hasFailed: true };
  }
}

/** The real backend inside the app; in `pnpm dev` opened in a plain browser, a stand-in that forgets. */
export async function resolveSettingsApi(): Promise<SettingsApi> {
  if (import.meta.env.DEV && !isTauri()) {
    const { createFakeSettingsApi } = await import("./settings-api.fake");
    return createFakeSettingsApi(new URLSearchParams(window.location.search));
  }
  return tauriSettingsApi;
}
