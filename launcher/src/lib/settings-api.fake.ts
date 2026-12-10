import { NOTHING_SAVED, type SavedSettings } from "./saved-settings";
import type { SettingsApi } from "./settings-api";

/** How long the fake administrator prompt takes to be answered. */
const FAKE_PROMPT_MS = 1200;

/**
 * Stand-in for the browser, kept in memory. `?settings=unreadable` fails to load and `?settings=readonly`
 * fails to save, to see both notices. `?isolation=declined` answers no to the administrator prompt and
 * `?isolation=unsupported` is a system without isolation.
 */
export function createFakeSettingsApi(params: URLSearchParams): SettingsApi {
  const mode = params.get("settings");
  const isolation = params.get("isolation");
  let saved: SavedSettings =
    params.get("game") === "noisolation" ? { ...NOTHING_SAVED, isolateGame: true } : NOTHING_SAVED;
  let isSetUp = false;
  return {
    load: () => (mode === "unreadable" ? Promise.reject(new Error("fake: cannot read")) : Promise.resolve(saved)),
    saveJvm: (jvm) => {
      if (mode !== null) return Promise.reject(new Error("fake: cannot save"));
      saved = { ...saved, jvm };
      return Promise.resolve();
    },
    saveTarget: (target) => {
      if (mode !== null) return Promise.reject(new Error("fake: cannot save"));
      saved = { ...saved, target };
      return Promise.resolve();
    },
    isolationStatus: () =>
      Promise.resolve({ supported: isolation !== "unsupported", needsAdminSetup: !isSetUp }),
    setIsolation: async (enabled) => {
      if (enabled && !isSetUp) {
        await new Promise((resolve) => setTimeout(resolve, FAKE_PROMPT_MS));
        if (isolation === "declined") throw { kind: "declined" };
        isSetUp = true;
      }
      saved = { ...saved, isolateGame: enabled };
    },
  };
}
