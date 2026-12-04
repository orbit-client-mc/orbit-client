/**
 * A project's page and its versions, and where on this launcher it can go. The shapes mirror
 * `src-tauri/src/modrinth.rs`; every text here is the author's, and only `body` is ever shown as
 * anything but plain text (see `components/project/Description`).
 */

import { type PackSummary, playablePacks } from "./packs";
import {
  type FixedTarget,
  fixedChoice,
  newestFirst,
  ORBIT_MODS_VERSION,
  packIdOf,
  packTarget,
  type PlayTarget,
  takesMods,
} from "./targets";

export type ProjectKind = "mod" | "modpack";
export type Channel = "release" | "beta" | "alpha";

export interface GalleryImage {
  readonly url: string;
  readonly fullUrl: string;
  readonly title: string | null;
  readonly description: string | null;
}

export interface ProjectPage {
  readonly projectId: string;
  readonly kind: ProjectKind;
  readonly title: string;
  readonly description: string;
  /** Markdown and HTML. */
  readonly body: string;
  readonly iconUrl: string | null;
  readonly downloads: number;
  readonly followers: number;
  readonly categories: readonly string[];
  readonly license: string | null;
  readonly published: string;
  readonly updated: string;
  readonly gallery: readonly GalleryImage[];
}

export interface ProjectVersion {
  readonly id: string;
  readonly number: string;
  readonly name: string;
  readonly channel: Channel;
  /** Only the Minecraft versions the launcher plays mods on. */
  readonly minecraft: readonly string[];
  readonly published: string;
  readonly downloads: number;
}

export const CHANNEL_LABEL: Readonly<Record<Channel, string>> = {
  release: "Estable",
  beta: "Beta",
  alpha: "Alfa",
};

/** What the Mods screen is showing; the app keeps it, so Play can send the player to one of them. */
export interface BrowseView {
  readonly kind: ProjectKind;
  readonly tabs: Readonly<Record<ProjectKind, BrowseTab>>;
}

export type BrowseTab = "search" | "installed";

export const INITIAL_BROWSE_VIEW: BrowseView = { kind: "mod", tabs: { mod: "search", modpack: "search" } };

export function showTab(view: BrowseView, kind: ProjectKind, tab: BrowseTab): BrowseView {
  return { kind, tabs: { ...view.tabs, [kind]: tab } };
}

/** `null` asks for every version. */
export function versionsFor(versions: readonly ProjectVersion[], minecraft: string | null): readonly ProjectVersion[] {
  return minecraft === null ? versions : versions.filter((version) => version.minecraft.includes(minecraft));
}

export function playsOn(versions: readonly ProjectVersion[], minecraft: string): boolean {
  return versions.some((version) => version.minecraft.includes(minecraft));
}

/**
 * The one the launcher installs when none is chosen: the newest release, or without one the newest
 * of any kind (`Modrinth::newest` in Rust). `versions` come newest first.
 */
export function recommendedVersion(versions: readonly ProjectVersion[], minecraft: string): ProjectVersion | null {
  const found = versionsFor(versions, minecraft);
  return found.find((version) => version.channel === "release") ?? found[0] ?? null;
}

export function versionLabel(version: ProjectVersion): string {
  return version.number.trim() || version.name.trim() || version.id;
}

/** Where a mod can be added: an instance, which is what says its Minecraft. */
export interface Destination {
  readonly target: PlayTarget;
  readonly label: string;
  readonly minecraft: string;
}

export type DestinationType = "orbit" | "fabric" | "modpack";
export const DESTINATION_TYPES: readonly DestinationType[] = ["orbit", "fabric", "modpack"];

const ORBIT_DESTINATION: Destination = {
  target: `${ORBIT_MODS_VERSION}-orbit` as PlayTarget,
  label: "Orbit",
  minecraft: ORBIT_MODS_VERSION,
};

function fabricDestination(minecraft: string): Destination {
  return { target: `${minecraft}-fabric`, label: "Fabric", minecraft };
}

function packDestinations(packs: readonly PackSummary[]): readonly Destination[] {
  return playablePacks(packs).flatMap((pack) =>
    pack.minecraft === null || pack.name === null
      ? []
      : [{ target: packTarget(pack.id), label: pack.name, minecraft: pack.minecraft }],
  );
}

export function destinationType(destination: Destination): DestinationType {
  if (packIdOf(destination.target) !== null) return "modpack";
  return destination.target === ORBIT_DESTINATION.target ? "orbit" : "fabric";
}

/** The destinations of one type: Orbit has one, Fabric one per version, then each playable pack. */
export function destinationsOfType(
  type: DestinationType,
  gameVersions: readonly string[],
  packs: readonly PackSummary[],
): readonly Destination[] {
  if (type === "orbit") return [ORBIT_DESTINATION];
  if (type === "modpack") return packDestinations(packs);
  return gameVersions.map(fabricDestination);
}

/**
 * Where picking a type adds mods: on the same Minecraft when the type has it. `null` when the type
 * has nowhere to add them.
 */
export function switchDestination(
  type: DestinationType,
  current: Destination,
  gameVersions: readonly string[],
  packs: readonly PackSummary[],
): Destination | null {
  // Any Minecraft a destination has is one Fabric can play, listed right now or not.
  if (type === "fabric") return fabricDestination(current.minecraft);
  const options = destinationsOfType(type, gameVersions, packs);
  return options.find((option) => option.minecraft === current.minecraft) ?? options[0] ?? null;
}

/** The destination a fixed target is, if it takes mods. */
function fixedDestination(target: PlayTarget): Destination | null {
  if (target === ORBIT_DESTINATION.target) return ORBIT_DESTINATION;
  if (packIdOf(target) !== null || !takesMods(target)) return null;
  return fabricDestination(fixedChoice(target as FixedTarget).version);
}

/**
 * The player's pick, or else what Play launches, or else Orbit. `null` while the packs are still
 * being read and the answer may be one of them.
 */
export function pickDestination(
  picked: PlayTarget | null,
  playTarget: PlayTarget,
  packs: readonly PackSummary[] | null,
): Destination | null {
  const ofPacks = packDestinations(packs ?? []);
  for (const wanted of [picked, playTarget]) {
    if (wanted === null) continue;
    const found = ofPacks.find((destination) => destination.target === wanted) ?? fixedDestination(wanted);
    if (found !== null) return found;
    if (packs === null && packIdOf(wanted) !== null) return null;
  }
  return ORBIT_DESTINATION;
}

/** The Minecraft versions a project has files for, newest first. */
export function minecraftsOf(versions: readonly ProjectVersion[]): readonly string[] {
  return newestFirst(versions.flatMap((version) => version.minecraft));
}

/** "25 nov 2026"; nothing for what is not a date. */
export function describeDate(iso: string): string {
  const date = new Date(iso);
  if (!/^\d{4}-\d{2}-\d{2}T/.test(iso) || Number.isNaN(date.getTime())) return "";
  const parts = new Intl.DateTimeFormat("es-ES", { day: "numeric", month: "short", year: "numeric" });
  const value = Object.fromEntries(parts.formatToParts(date).map((part) => [part.type, part.value]));
  return `${value.day} ${value.month.replace(".", "")} ${value.year}`;
}

export function modrinthPageUrl(projectId: string): string {
  return `https://modrinth.com/project/${encodeURIComponent(projectId)}`;
}
