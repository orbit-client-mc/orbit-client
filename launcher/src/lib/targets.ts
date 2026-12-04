import type { PackSummary } from "./packs";

/**
 * What can be played, as one string. Mirrors `PlayTarget` in `src-tauri/src/game/target.rs`: a
 * version and mode the launcher knows (only the combinations that work), or a Modrinth modpack.
 */
export type FixedTarget = "1.8.9-orbit" | "26.1.2-orbit" | `${string}-vanilla` | `${string}-fabric`;
export type PackTarget = `pack:${string}`;
export type PlayTarget = FixedTarget | PackTarget;

export type FixedMode = "vanilla" | "orbit" | "fabric";
export type GameMode = FixedMode | "modpack";

export interface TargetChoice {
  readonly version: string;
  readonly mode: FixedMode;
}

/** The Minecraft Orbit's mods are built for. */
export const ORBIT_MODS_VERSION = "26.1.2";
/** The versions Orbit comes in, newest first. */
export const ORBIT_VERSIONS: readonly string[] = [ORBIT_MODS_VERSION, "1.8.9"];
export const MODES: readonly GameMode[] = ["vanilla", "orbit", "fabric", "modpack"];
export const MODE_LABEL: Readonly<Record<GameMode, string>> = {
  vanilla: "Vanilla",
  orbit: "Orbit",
  fabric: "Fabric",
  modpack: "Modpack",
};

/** What a launcher plays until the player picks something else: what it always played. */
export const DEFAULT_TARGET: FixedTarget = "1.8.9-orbit";

const ORBIT_189: TargetChoice = { version: "1.8.9", mode: "orbit" };
/** One or two digits per part, written the only way a release writes them. */
const VERSION_SHAPE = /^([1-9]\d?|0)\.([1-9]\d?|0)(\.([1-9]\d?|0))?$/;
const FIRST_FABRIC_MINOR = 14;
/** Releases are named by year from 26 on. */
const FIRST_YEAR_MAJOR = 26;
const PACK_PREFIX = "pack:";
/** A Modrinth project id, as the backend accepts it. */
const PROJECT_ID = /^[A-Za-z0-9]{1,64}$/;

export function packTarget(projectId: string): PackTarget {
  return `${PACK_PREFIX}${projectId}`;
}

export function isPackTarget(target: PlayTarget): target is PackTarget {
  return target.startsWith(PACK_PREFIX);
}

/** The modpack's Modrinth id, or `null` for a target that is not a modpack. */
export function packIdOf(target: PlayTarget): string | null {
  return isPackTarget(target) ? target.slice(PACK_PREFIX.length) : null;
}

/** Whether Vanilla and Fabric can play it. Mirrors `GameVersion` in the backend. */
export function isGameVersion(text: string): boolean {
  if (!VERSION_SHAPE.test(text)) return false;
  const [major, minor] = text.split(".").map(Number);
  return (major === 1 && minor >= FIRST_FABRIC_MINOR) || major >= FIRST_YEAR_MAJOR;
}

function parseFixed(target: string): TargetChoice | null {
  if (target === "1.8.9-orbit") return ORBIT_189;
  if (target === `${ORBIT_MODS_VERSION}-orbit`) return { version: ORBIT_MODS_VERSION, mode: "orbit" };
  const [, version, mode] = /^(.*)-(vanilla|fabric)$/.exec(target) ?? [];
  return version !== undefined && isGameVersion(version) ? { version, mode: mode as FixedMode } : null;
}

function isFixed(target: string): target is FixedTarget {
  return parseFixed(target) !== null;
}

export function isPlayTarget(value: unknown): value is PlayTarget {
  if (typeof value !== "string") return false;
  if (isFixed(value)) return true;
  return value.startsWith(PACK_PREFIX) && PROJECT_ID.test(value.slice(PACK_PREFIX.length));
}

export function fixedChoice(target: FixedTarget): TargetChoice {
  // Every `FixedTarget` the launcher makes parses; the saved one is checked with `isPlayTarget`.
  return parseFixed(target) ?? ORBIT_189;
}

/** By their numbers, newest first, without repeats: "1.20.10" is newer than "1.20.9". */
export function newestFirst(versions: readonly string[]): string[] {
  const parts = (version: string) => version.split(".").map(Number);
  return [...new Set(versions)].sort((a, b) => {
    const [left, right] = [parts(a), parts(b)];
    for (let at = 0; at < Math.max(left.length, right.length); at += 1) {
      const difference = (right[at] ?? -1) - (left[at] ?? -1);
      if (difference !== 0) return difference;
    }
    return 0;
  });
}

export function modeOfTarget(target: PlayTarget): GameMode {
  return isFixed(target) ? fixedChoice(target).mode : "modpack";
}

/** "Minecraft 26.1.2 · Orbit", or a modpack's Minecraft and name. */
export function describeTarget(target: PlayTarget, packs: readonly PackSummary[] | null): string {
  if (isFixed(target)) {
    const { version, mode } = fixedChoice(target);
    return `Minecraft ${version} · ${MODE_LABEL[mode]}`;
  }
  const pack = packs?.find((candidate) => candidate.id === packIdOf(target));
  if (!pack?.minecraft || !pack.name) return MODE_LABEL.modpack;
  return `Minecraft ${pack.minecraft} · ${pack.name}`;
}

export function targetOf(version: string, mode: GameMode): FixedTarget | null {
  if (mode === "modpack") return null;
  const target = `${version}-${mode}`;
  return isFixed(target) ? target : null;
}

/**
 * The versions a mode can play, newest first: the only ones offered once it is picked.
 * `gameVersions` is the list of the ones Vanilla and Fabric offer.
 */
export function versionsOfMode(mode: FixedMode, gameVersions: readonly string[]): readonly string[] {
  return mode === "orbit" ? ORBIT_VERSIONS : gameVersions;
}

/**
 * What picking a mode that is not "modpack" plays. It keeps the Minecraft being played when the
 * mode has it, and otherwise takes the mode's newest. `packVersion` is the Minecraft of the modpack
 * being left, `null` when there is none or it is not known.
 */
export function modeTarget(
  current: PlayTarget,
  packVersion: string | null,
  mode: FixedMode,
  gameVersions: readonly string[],
): FixedTarget {
  const own = isFixed(current) ? fixedChoice(current).version : packVersion;
  const kept = own === null ? null : targetOf(own, mode);
  const newest = versionsOfMode(mode, gameVersions)[0] ?? ORBIT_MODS_VERSION;
  return kept ?? (`${newest}-${mode}` as FixedTarget);
}

/** Whether the target has a mods folder the launcher manages. */
export function takesMods(target: PlayTarget): boolean {
  if (!isFixed(target)) return packIdOf(target) !== null;
  return target === `${ORBIT_MODS_VERSION}-orbit` || fixedChoice(target).mode === "fabric";
}

/** One line about what a target brings, when its name does not say it all. */
export function targetNote(target: PlayTarget, instanceDir: string | null): string | null {
  if (target === `${ORBIT_MODS_VERSION}-orbit`) {
    return "Fabric con mods de rendimiento y shaders (Iris). Todavía no incluye nuestro mod.";
  }
  if (!isFixed(target) || fixedChoice(target).mode !== "fabric") return null;
  return instanceDir === null
    ? "Fabric sin mods. Pon tus .jar en la carpeta mods de esta instancia."
    : `Fabric sin mods. Pon tus .jar en ${instanceDir}\\mods`;
}
