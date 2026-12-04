import { invoke, isTauri } from "@tauri-apps/api/core";
import { listen } from "@tauri-apps/api/event";
import type { SearchPage } from "./mods";
import type { PackInstalled, PackProgress, PackRemoved, PackSummary } from "./packs";

/**
 * The launcher's modpack backend. Every method rejects with the backend's serialized `PackError`
 * (or a string for an IPC failure).
 */
export interface PacksApi {
  search(minecraft: string, query: string, offset: number): Promise<SearchPage>;
  list(): Promise<PackSummary[]>;
  /**
   * Installs that version of the project, or without one its newest for that Minecraft; progress
   * arrives through `onProgress`.
   */
  install(projectId: string, minecraft: string, versionId?: string): Promise<PackInstalled>;
  /** Whether there was an install to stop. */
  cancelInstall(): Promise<boolean>;
  remove(id: string): Promise<PackRemoved>;
  /** Opens the folder that keeps the worlds and screenshots of removed packs. */
  openKept(): Promise<void>;
  /** Resolves to a function that stops listening. */
  onProgress(handler: (progress: PackProgress) => void): Promise<() => void>;
}

const PROGRESS_EVENT = "pack:progress";

export const tauriPacksApi: PacksApi = {
  search: (minecraft, query, offset) => invoke<SearchPage>("packs_search", { minecraft, query, offset }),
  list: () => invoke<PackSummary[]>("packs_list"),
  install: (projectId, minecraft, versionId) =>
    invoke<PackInstalled>("packs_install", { projectId, minecraft, versionId }),
  cancelInstall: () => invoke<boolean>("packs_install_cancel"),
  remove: (id) => invoke<PackRemoved>("packs_remove", { id }),
  openKept: () => invoke<void>("packs_open_kept"),
  onProgress: (handler) => listen<PackProgress>(PROGRESS_EVENT, (event) => handler(event.payload)),
};

/** The real backend inside the app; a scripted fake in `pnpm dev` opened in a plain browser. */
export async function resolvePacksApi(): Promise<PacksApi> {
  if (import.meta.env.DEV && !isTauri()) {
    const { createFakePacksApi } = await import("./packs-api.fake");
    return createFakePacksApi(new URLSearchParams(window.location.search));
  }
  return tauriPacksApi;
}
