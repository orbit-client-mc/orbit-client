import { useCallback, useEffect, useRef, useState } from "react";
import { type Added, createLatest, describeAdded, describeModsError, type InstalledMod } from "@/lib/mods";
import type { ModsApi } from "@/lib/mods-api";
import type { PlayTarget } from "@/lib/targets";

export interface Notice {
  readonly tone: "ok" | "error";
  readonly text: string;
}

export interface ModsController {
  /** `null` while the first answer is on its way. */
  readonly installed: readonly InstalledMod[] | null;
  /** The project or file being changed; one change at a time. */
  readonly working: string | null;
  readonly notice: Notice | null;
  dismissNotice(): void;
  /** Without `versionId`, the project's best version. */
  install(projectId: string, versionId?: string): void;
  setEnabled(file: string, enabled: boolean): void;
  remove(file: string): void;
}

/** Something that belongs to one instance, so that it is never shown for another. */
interface Of<T> {
  readonly target: PlayTarget;
  readonly value: T;
}

/**
 * What `target` has, and the changes to it. `null` while no mods are on screen: nothing is read,
 * and a change already under way still ends and keeps what it has to say.
 */
export function useMods(api: ModsApi, target: PlayTarget | null): ModsController {
  const [listed, setListed] = useState<Of<readonly InstalledMod[]> | null>(null);
  const [working, setWorking] = useState<string | null>(null);
  const [noted, setNoted] = useState<Of<Notice> | null>(null);
  const [nextRead] = useState(createLatest);
  const isWorking = useRef(false);

  const setNotice = useCallback(
    (notice: Notice | null) => setNoted(notice === null || target === null ? null : { target, value: notice }),
    [target],
  );

  const refresh = useCallback(() => {
    if (target === null) return Promise.resolve();
    const isLatest = nextRead();
    return api.list(target).then(
      (mods) => {
        if (isLatest()) setListed({ target, value: mods });
      },
      (error: unknown) => {
        if (!isLatest()) return;
        setListed({ target, value: [] });
        setNotice({ tone: "error", text: describeModsError(error) });
      },
    );
  }, [api, target, nextRead, setNotice]);

  // A change ends by reading what is on screen then, which may no longer be what it changed.
  const latestRefresh = useRef(refresh);
  useEffect(() => {
    latestRefresh.current = refresh;
    void refresh();
  }, [refresh]);

  function change(subject: string, work: (target: PlayTarget) => Promise<Notice | null>) {
    if (isWorking.current || target === null) return;
    isWorking.current = true;
    setWorking(subject);
    setNotice(null);
    work(target)
      .then(setNotice, (error: unknown) => setNotice({ tone: "error", text: describeModsError(error) }))
      .then(() => latestRefresh.current())
      .finally(() => {
        isWorking.current = false;
        setWorking(null);
      });
  }

  return {
    installed: listed?.target === target ? listed.value : null,
    working,
    notice: noted?.target === target ? noted.value : null,
    dismissNotice: () => setNoted(null),
    install: (projectId, versionId) =>
      change(projectId, async (into) => {
        const added: Added = await api.install(into, projectId, versionId);
        return { tone: "ok", text: describeAdded(added) };
      }),
    setEnabled: (file, enabled) =>
      change(file, async (into) => {
        await api.setEnabled(into, file, enabled);
        return null;
      }),
    remove: (file) =>
      change(file, async (from) => {
        const { keptFile } = await api.remove(from, file);
        return keptFile
          ? { tone: "ok", text: `Habías cambiado ${file}: se queda en la carpeta como archivo tuyo.` }
          : { tone: "ok", text: `Quitado ${file}.` };
      }),
  };
}
