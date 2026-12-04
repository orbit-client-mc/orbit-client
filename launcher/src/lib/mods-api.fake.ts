import type { InstalledMod, ModHit, ModsError } from "./mods";
import type { ModsApi } from "./mods-api";

/**
 * A stand-in for the backend in `pnpm dev` without Tauri.
 *
 *   ?mods=offline    search fails as if there were no network
 *   ?mods=conflict   adding is refused over another version of a mod
 */

const HITS: readonly ModHit[] = [
  ["AANobbMI", "Sodium", "jellysquid3", "A rendering engine that raises the frame rate.", 257_525_711],
  ["mOgUt4GM", "Mod Menu", "Prospector", "Adds a menu to see the installed mods.", 112_000_000],
  ["w7ThoJFB", "Zoomify", "isxander", "A zoom mod with <b>many</b> options, shown as plain text.", 18_400_000],
  ["9s6osm5g", "Cloth Config API", "shedaniel", "Configuration screens for mods.", 96_000_000],
].map(([projectId, title, author, description, downloads]) => ({
  projectId: projectId as string,
  slug: (title as string).toLowerCase(),
  title: title as string,
  author: author as string,
  description: description as string,
  downloads: downloads as number,
  iconUrl: null,
}));

const entry = (file: string, over: Partial<InstalledMod> = {}): InstalledMod => ({
  file,
  source: "modrinth",
  projectId: null,
  versionId: null,
  enabled: true,
  present: true,
  dependency: false,
  toggleable: true,
  removable: true,
  ...over,
});

export function createFakeModsApi(params: URLSearchParams): ModsApi {
  const scenario = params.get("mods") ?? "ok";
  const base = (file: string, projectId: string, dependency = false) =>
    entry(file, { source: "base", projectId, dependency, removable: false });
  let installed: InstalledMod[] = [
    base("fabric-api-0.155.3+26.1.2.jar", "P7dR8mSH", true),
    base("sodium-fabric-0.9.2+mc26.1.2.jar", "AANobbMI"),
    entry("my-own-mod.jar", { source: "local", toggleable: false, removable: false }),
  ];
  const wait = () => new Promise((resolve) => setTimeout(resolve, 350));
  const forTarget = (target: string) => (target === "26.1.2-orbit" ? installed : installed.filter((m) => m.source !== "base"));

  return {
    search: async (_target, query, offset) => {
      await wait();
      if (scenario === "offline") throw { kind: "network", message: "offline" } satisfies ModsError;
      const found = HITS.filter((hit) => hit.title.toLowerCase().includes(query.trim().toLowerCase()));
      return { hits: found.slice(offset, offset + 20), total: found.length, offset };
    },
    list: async (target) => forTarget(target),
    install: async (_target, projectId, versionId) => {
      await wait();
      if (scenario === "conflict") throw { kind: "versionConflict", name: "Sodium" } satisfies ModsError;
      const file = `${HITS.find((hit) => hit.projectId === projectId)?.slug.split(" ").join("-")}-1.0.jar`;
      installed = [...installed, entry(file, { projectId, versionId: versionId ?? "v4" })];
      return { files: [file], disabledDependencies: [], prereleases: [] };
    },
    setEnabled: async (_target, file, enabled) => {
      installed = installed.map((m) => (m.file === file ? { ...m, enabled } : m));
    },
    remove: async (_target, file) => {
      installed = installed.filter((m) => m.file !== file);
      return { keptFile: false };
    },
  };
}
