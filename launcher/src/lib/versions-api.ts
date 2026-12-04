import { invoke, isTauri } from "@tauri-apps/api/core";
import { isGameVersion } from "./targets";

/** The versions Vanilla and Fabric offer, newest first. Mirrors `GameVersions` in the backend. */
export interface GameVersions {
  readonly versions: readonly string[];
  /** `false` while this is only the short list of a launcher that never got the real one. */
  readonly isComplete: boolean;
}

export const FALLBACK_VERSIONS: GameVersions = { versions: ["26.1.2", "1.21.11"], isComplete: false };

/** While the list is being read: the short one, with nothing yet to say it will stay short. */
export const LOADING_VERSIONS: GameVersions = { versions: FALLBACK_VERSIONS.versions, isComplete: true };

export const INCOMPLETE_NOTE = "No se pudo leer la lista completa. Con conexión, reinicia el launcher para verlas todas.";

export interface VersionsApi {
  list(): Promise<GameVersions>;
}

/** What came from outside the window, checked; the short list if it is not a list of versions. */
export function checkedVersions(answer: unknown): GameVersions {
  const { versions, isComplete } = (answer ?? {}) as { versions?: unknown; isComplete?: unknown };
  const playable = Array.isArray(versions)
    ? versions.filter((version): version is string => typeof version === "string" && isGameVersion(version))
    : [];
  return playable.length === 0 ? FALLBACK_VERSIONS : { versions: playable, isComplete: isComplete === true };
}

export const tauriVersionsApi: VersionsApi = {
  list: async () => checkedVersions(await invoke<unknown>("game_versions")),
};

/** The real backend inside the app; a scripted fake in `pnpm dev` opened in a plain browser. */
export async function resolveVersionsApi(): Promise<VersionsApi> {
  if (import.meta.env.DEV && !isTauri()) {
    const { createFakeVersionsApi } = await import("./versions-api.fake");
    return createFakeVersionsApi(new URLSearchParams(window.location.search));
  }
  return tauriVersionsApi;
}
