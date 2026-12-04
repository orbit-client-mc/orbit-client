import type { ModHit } from "./mods";
import type { PackError, PackProgress, PackSummary } from "./packs";
import type { PacksApi } from "./packs-api";

/**
 * DEV ONLY: a stand-in for the backend in `pnpm dev` without Tauri. `?packs=` picks the scenario:
 *   ok (default)   one pack installed and one damaged folder
 *   empty          nothing installed
 *   offline        search fails as if there were no network
 *   fail           installing stops over a file that does not match
 *   held           removing is refused because a file is open
 */

const HITS: readonly ModHit[] = [
  ["1KVo5zza", "Fabulously Optimized", "robotkoer", "Rendimiento y parecido a OptiFine.", 9_800_000],
  ["BYfVnHa7", "Simply Optimized", "HyperSoop", "El conjunto mínimo para ir rápido.", 2_100_000],
  ["5FFgwNNP", "Cobblemon Official", "Cobblemon", "Un pack con <b>criaturas</b>, mostrado como texto.", 3_400_000],
].map(([projectId, title, author, description, downloads]) => ({
  projectId: projectId as string,
  slug: (title as string).toLowerCase(),
  title: title as string,
  author: author as string,
  description: description as string,
  downloads: downloads as number,
  iconUrl: null,
}));

const STEP_MS = 400;
const STEPS = 10;
const TOTAL_BYTES = 480 * 1024 * 1024;

const installedAs = (id: string, name: string, minecraft: string): PackSummary => ({
  id,
  name,
  versionNumber: "12.3.0",
  minecraft,
  iconUrl: null,
  problem: null,
});

export function createFakePacksApi(params: URLSearchParams): PacksApi {
  const scenario = params.get("packs") ?? "ok";
  let packs: PackSummary[] =
    scenario === "empty"
      ? []
      : [
          installedAs("1KVo5zza", "Fabulously Optimized", "1.21.11"),
          { id: "AbC123", name: null, versionNumber: null, minecraft: null, iconUrl: null, problem: "corrupt" },
        ];
  const handlers = new Set<(progress: PackProgress) => void>();
  let cancel: (() => void) | null = null;
  const wait = (ms = 350) => new Promise((resolve) => setTimeout(resolve, ms));
  const fail = (error: PackError) => Promise.reject(error);

  return {
    search: async (_minecraft, query, offset) => {
      await wait();
      if (scenario === "offline") return fail({ kind: "network", url: "https://api.modrinth.com", message: "offline" });
      const found = HITS.filter((hit) => hit.title.toLowerCase().includes(query.trim().toLowerCase()));
      return { hits: found.slice(offset, offset + 20), total: found.length, offset };
    },
    list: async () => packs,
    install: async (projectId, minecraft, _versionId) => {
      if (cancel !== null) return fail({ kind: "busy" });
      let isCancelled = false;
      cancel = () => {
        isCancelled = true;
      };
      for (let step = 0; step <= STEPS && !isCancelled; step++) {
        const stage = step === STEPS ? "extracting" : step < 2 ? "pack" : "files";
        const progress: PackProgress = { stage, doneBytes: (TOTAL_BYTES * step) / STEPS, totalBytes: TOTAL_BYTES };
        handlers.forEach((handler) => handler(progress));
        await wait(STEP_MS);
      }
      cancel = null;
      if (isCancelled) return fail({ kind: "cancelled" });
      if (scenario === "fail") return fail({ kind: "integrity", file: "mods/sodium.jar" });
      const hit = HITS.find((candidate) => candidate.projectId === projectId);
      const pack = installedAs(projectId, hit?.title ?? projectId, minecraft);
      packs = [...packs, pack];
      return { pack, skippedFiles: 2 };
    },
    cancelInstall: async () => {
      if (cancel === null) return false;
      cancel();
      return true;
    },
    remove: async (id) => {
      await wait();
      if (scenario === "held") return fail({ kind: "removeDenied", message: "held" });
      packs = packs.filter((pack) => pack.id !== id);
      return { keptDir: `C:\\Users\\jugador\\AppData\\Roaming\\PvPClient\\kept\\Modpack 2026-11-28` };
    },
    openKept: async () => undefined,
    onProgress: async (handler) => {
      handlers.add(handler);
      return () => handlers.delete(handler);
    },
  };
}
