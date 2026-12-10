import { invoke, isTauri } from "@tauri-apps/api/core";

/** Why the launcher did not update itself. Mirrors `UpdateFailure` in the backend, without its detail. */
export type UpdateFailure = { readonly kind: "gameOpen" } | { readonly kind: "declined" } | { readonly kind: "failed" };

/** Asks the backend whether a newer launcher has been released, installs it, or opens where to get it. */
export interface UpdateApi {
  /** The newer version, or `null` when this launcher is the newest or the release could not be read. */
  check(): Promise<string | null>;
  /**
   * Downloads and starts the newer installer, which closes this launcher and opens the new one.
   * Settles only when that did not happen, with why.
   */
  install(): Promise<UpdateFailure>;
  /** Opens the newest release's page; the backend decides the address. */
  openDownload(): Promise<void>;
}

const VERSION = /^\d{1,5}\.\d{1,5}\.\d{1,5}$/;

/** What came from outside the window, checked: a plain `X.Y.Z` or nothing. */
export function checkedUpdate(answer: unknown): string | null {
  return typeof answer === "string" && VERSION.test(answer) ? answer : null;
}

/** A rejection from outside the window, checked: a reason the player can act on, or a plain failure. */
export function checkedFailure(error: unknown): UpdateFailure {
  const kind = (error as { kind?: unknown } | null | undefined)?.kind;
  return kind === "gameOpen" || kind === "declined" ? { kind } : { kind: "failed" };
}

const FAILURE_TEXT: Record<UpdateFailure["kind"], string> = {
  gameOpen: "Cierra el juego para actualizar.",
  declined: "Hace falta aceptar el permiso de Windows.",
  failed: "No se pudo actualizar.",
};

export function failureText(failure: UpdateFailure): string {
  return FAILURE_TEXT[failure.kind];
}

export const tauriUpdateApi: UpdateApi = {
  check: async () => checkedUpdate(await invoke<unknown>("launcher_update")),
  install: async () => {
    try {
      await invoke("launcher_update_install");
      // The launcher closes when the installer starts; an answer means it did not.
      return { kind: "failed" };
    } catch (error) {
      return checkedFailure(error);
    }
  },
  openDownload: () => invoke("open_launcher_download"),
};

/** The real backend inside the app; a scripted fake in `pnpm dev` opened in a plain browser. */
export async function resolveUpdateApi(): Promise<UpdateApi> {
  if (import.meta.env.DEV && !isTauri()) {
    const { createFakeUpdateApi } = await import("./update-api.fake");
    return createFakeUpdateApi(new URLSearchParams(window.location.search));
  }
  return tauriUpdateApi;
}
