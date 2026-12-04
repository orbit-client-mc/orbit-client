import { invoke, isTauri } from "@tauri-apps/api/core";
import type { ProjectPage, ProjectVersion } from "./content";

/** What a project's page needs. Both reads reject with a `ModsError`. */
export interface ContentApi {
  page(projectId: string): Promise<ProjectPage>;
  versions(projectId: string): Promise<ProjectVersion[]>;
  /** In the player's browser. The backend opens only pages of `https://modrinth.com/`. */
  openLink(url: string): Promise<void>;
}

export const tauriContentApi: ContentApi = {
  page: (projectId) => invoke<ProjectPage>("project_page", { projectId }),
  versions: (projectId) => invoke<ProjectVersion[]>("project_versions", { projectId }),
  openLink: (url) => invoke<void>("open_modrinth_page", { url }),
};

/** The real backend inside the app; a scripted fake in `pnpm dev` opened in a plain browser. */
export async function resolveContentApi(): Promise<ContentApi> {
  if (import.meta.env.DEV && !isTauri()) {
    const { createFakeContentApi } = await import("./content-api.fake");
    return createFakeContentApi(new URLSearchParams(window.location.search));
  }
  return tauriContentApi;
}
