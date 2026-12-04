import { invoke, isTauri } from "@tauri-apps/api/core";
import type { Added, InstalledMod, Removed, SearchPage } from "./mods";
import type { PlayTarget } from "./targets";

export interface ModsApi {
  search(target: PlayTarget, query: string, offset: number): Promise<SearchPage>;
  list(target: PlayTarget): Promise<InstalledMod[]>;
  /** Adds the project with everything it requires; without `versionId`, its best version. */
  install(target: PlayTarget, projectId: string, versionId?: string): Promise<Added>;
  setEnabled(target: PlayTarget, file: string, enabled: boolean): Promise<void>;
  remove(target: PlayTarget, file: string): Promise<Removed>;
}

export const tauriModsApi: ModsApi = {
  search: (target, query, offset) => invoke<SearchPage>("mods_search", { target, query, offset }),
  list: (target) => invoke<InstalledMod[]>("mods_list", { target }),
  install: (target, projectId, versionId) => invoke<Added>("mods_install", { target, projectId, versionId }),
  setEnabled: (target, file, enabled) => invoke<void>("mods_set_enabled", { target, file, enabled }),
  remove: (target, file) => invoke<Removed>("mods_remove", { target, file }),
};

/** The real backend inside the app; a scripted fake in `pnpm dev` opened in a plain browser. */
export async function resolveModsApi(): Promise<ModsApi> {
  if (import.meta.env.DEV && !isTauri()) {
    const { createFakeModsApi } = await import("./mods-api.fake");
    return createFakeModsApi(new URLSearchParams(window.location.search));
  }
  return tauriModsApi;
}
