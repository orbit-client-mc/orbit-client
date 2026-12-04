import { useCallback, useEffect, useRef, useState } from "react";
import {
  describeInstalled,
  describePackError,
  type PackError,
  type PackProgress,
  type PackRemoved,
  type PackSummary,
} from "@/lib/packs";
import type { PacksApi } from "@/lib/packs-api";
import type { Notice } from "./use-mods";

export interface Installing {
  readonly projectId: string;
  readonly title: string;
  readonly progress: PackProgress | null;
  readonly isCancelling: boolean;
}

export interface PacksController {
  /** `null` while the first answer is on its way. */
  readonly packs: readonly PackSummary[] | null;
  readonly installing: Installing | null;
  /** How the last install ended, or why the list could not be read. */
  readonly notice: Notice | null;
  dismissNotice(): void;
  refresh(): void;
  /** One at a time. Resolves to the installed pack, or `null` when it did not happen. */
  install(projectId: string, title: string, minecraft: string, versionId?: string): Promise<PackSummary | null>;
  cancelInstall(): void;
  /** Rejects with the backend's `PackError`. */
  remove(id: string): Promise<PackRemoved>;
  openKept(): Promise<void>;
}

/**
 * The installed modpacks and the install that may be running. It lives with the app, so closing a
 * dialog or changing screens does not lose sight of a download.
 */
export function usePacks(api: PacksApi): PacksController {
  const [packs, setPacks] = useState<readonly PackSummary[] | null>(null);
  const [installing, setInstalling] = useState<Installing | null>(null);
  const [notice, setNotice] = useState<Notice | null>(null);
  const isInstalling = useRef(false);

  const refresh = useCallback(() => {
    api.list().then(setPacks, (error: unknown) => {
      setPacks((shown) => shown ?? []);
      setNotice({ tone: "error", text: describePackError(error) });
    });
  }, [api]);

  // Another launcher can install or remove while this window is in the background.
  useEffect(() => {
    refresh();
    window.addEventListener("focus", refresh);
    return () => window.removeEventListener("focus", refresh);
  }, [refresh]);

  useEffect(() => {
    let isActive = true;
    let stop: (() => void) | null = null;
    api
      .onProgress((progress) => {
        if (isActive) setInstalling((current) => (current === null ? null : { ...current, progress }));
      })
      .then((unlisten) => {
        if (isActive) stop = unlisten;
        else unlisten();
      })
      // Without progress the install still works, and says "Preparando…" until it ends.
      .catch((error: unknown) => console.error("pack progress is not available", error));
    return () => {
      isActive = false;
      stop?.();
    };
  }, [api]);

  async function install(
    projectId: string,
    title: string,
    minecraft: string,
    versionId?: string,
  ): Promise<PackSummary | null> {
    if (isInstalling.current) return null;
    isInstalling.current = true;
    setNotice(null);
    setInstalling({ projectId, title, progress: null, isCancelling: false });
    try {
      const installed = await api.install(projectId, minecraft, versionId);
      setNotice({ tone: "ok", text: describeInstalled(installed) });
      return installed.pack;
    } catch (error) {
      // Cancelling is what the player asked for, not a failure.
      const isCancelled = (error as PackError)?.kind === "cancelled";
      setNotice({ tone: isCancelled ? "ok" : "error", text: describePackError(error) });
      return null;
    } finally {
      isInstalling.current = false;
      setInstalling(null);
      refresh();
    }
  }

  function cancelInstall() {
    setInstalling((current) => (current === null ? null : { ...current, isCancelling: true }));
    api.cancelInstall().catch((error: unknown) => setNotice({ tone: "error", text: describePackError(error) }));
  }

  async function remove(id: string): Promise<PackRemoved> {
    try {
      const removed = await api.remove(id);
      // What the last install said may be about the pack that is gone.
      setNotice(null);
      return removed;
    } finally {
      refresh();
    }
  }

  return {
    packs,
    installing,
    notice,
    dismissNotice: () => setNotice(null),
    refresh,
    install,
    cancelInstall,
    remove,
    openKept: () => api.openKept(),
  };
}
