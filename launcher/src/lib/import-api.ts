import { invoke, isTauri } from "@tauri-apps/api/core";
import type { ImportReport, ImportScan, ImportSelection } from "./import-types";

/** The launcher's import backend. Both calls reject with a serialized `ImportError`. */
export interface ImportApi {
  /** The other launchers installed here and what each one has to import. */
  scan(): Promise<ImportScan>;
  run(sourceId: string, selection: ImportSelection): Promise<ImportReport>;
}

export const tauriImportApi: ImportApi = {
  scan: () => invoke<ImportScan>("import_scan"),
  run: (sourceId, selection) => invoke<ImportReport>("import_run", { sourceId, selection }),
};

/** The real backend inside the app; a scripted fake in `pnpm dev` opened in a plain browser. */
export async function resolveImportApi(): Promise<ImportApi> {
  if (import.meta.env.DEV && !isTauri()) {
    const { createFakeImportApi } = await import("./import-api.fake");
    return createFakeImportApi();
  }
  return tauriImportApi;
}
