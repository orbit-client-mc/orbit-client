import { useRef, useState } from "react";
import { describeIsolationError } from "@/lib/isolation";
import { startingJvm, startingTarget } from "@/lib/saved-settings";
import type { LoadedSettings, SettingsApi } from "@/lib/settings-api";
import type { PlayTarget } from "@/lib/targets";
import type { JvmSettings } from "@/lib/types";
import { createWriteQueue } from "@/lib/write-queue";

const LOAD_FAILED = "No se pudieron leer tus ajustes guardados. Lo que cambies ahora no se va a guardar.";
const SAVE_FAILED = "No se pudieron guardar los ajustes: al cerrar el launcher se pierden los últimos cambios.";

export interface SettingsController {
  readonly jvm: JvmSettings;
  /** What Play starts. */
  readonly target: PlayTarget;
  changeTarget(target: PlayTarget): void;
  /** What to tell the player when their settings are not being kept. */
  readonly notice: string | null;
  /** Changes some Java settings and saves them. */
  changeJvm(change: Partial<JvmSettings>): void;
  /** Whether the next launch of a downloaded version or modpack runs isolated. */
  readonly isolateGame: boolean;
  /** Turns isolation on or off; resolves with what to tell the player when it did not change. */
  changeIsolation(enabled: boolean): Promise<string | null>;
}

/**
 * The saved settings. Only what the player does is saved, right when they do it; nothing is written just
 * because the state exists, so starting values never replace saved ones.
 */
export function useSettings(api: SettingsApi, loaded: LoadedSettings): SettingsController {
  const [jvm, setJvm] = useState(() => startingJvm(loaded.saved));
  const [target, setTarget] = useState(() => startingTarget(loaded.saved));
  const [isolateGame, setIsolateGame] = useState(() => loaded.saved.isolateGame === true);
  const [hasUnsaved, setHasUnsaved] = useState(false);
  const [queue] = useState(() => createWriteQueue(setHasUnsaved));
  // The newest settings, so fast edits build on each other even before React draws again.
  const latest = useRef(jvm);

  function changeJvm(change: Partial<JvmSettings>) {
    const next = { ...latest.current, ...change };
    latest.current = next;
    setJvm(next);
    queue.push("jvm", () => api.saveJvm(next));
  }

  /** Not queued like the others: turning it on can wait on Windows' prompt, and may be refused. */
  async function changeIsolation(enabled: boolean): Promise<string | null> {
    try {
      await api.setIsolation(enabled);
      setIsolateGame(enabled);
      return null;
    } catch (error) {
      return describeIsolationError(error, enabled && isolateGame);
    }
  }

  function changeTarget(next: PlayTarget) {
    setTarget(next);
    queue.push("target", () => api.saveTarget(next));
  }

  return {
    jvm,
    target,
    changeTarget,
    notice: loaded.hasFailed ? LOAD_FAILED : hasUnsaved ? SAVE_FAILED : null,
    changeJvm,
    isolateGame,
    changeIsolation,
  };
}
