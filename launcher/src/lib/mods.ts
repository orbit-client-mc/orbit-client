/**
 * What the Mods screen shows and says. The shapes mirror `src-tauri/src/modrinth.rs` and
 * `src-tauri/src/game/fabric/manage.rs`; everything coming from Modrinth is shown as plain text.
 */

export interface ModHit {
  readonly projectId: string;
  readonly slug: string;
  readonly title: string;
  readonly author: string;
  readonly description: string;
  readonly downloads: number;
  readonly iconUrl: string | null;
}

export interface SearchPage {
  readonly hits: readonly ModHit[];
  readonly total: number;
  readonly offset: number;
}

export type ModSource = "base" | "modrinth" | "pack" | "local";

export interface InstalledMod {
  readonly file: string;
  readonly source: ModSource;
  readonly projectId: string | null;
  /** Which version of the project this is, when it is known. */
  readonly versionId: string | null;
  readonly enabled: boolean;
  /** `false` for an included mod not downloaded yet, or a file that disappeared. */
  readonly present: boolean;
  readonly dependency: boolean;
  readonly toggleable: boolean;
  readonly removable: boolean;
}

export interface Added {
  readonly files: readonly string[];
  readonly disabledDependencies: readonly string[];
  readonly prereleases: readonly string[];
}

export interface Removed {
  readonly keptFile: boolean;
}

export type ModsError =
  | { readonly kind: "noModsForTarget" }
  | { readonly kind: "busy" }
  | { readonly kind: "alreadyInstalled" }
  | { readonly kind: "noCompatibleVersion"; readonly name: string }
  | { readonly kind: "versionConflict"; readonly name: string }
  | { readonly kind: "incompatible"; readonly name: string; readonly with: string }
  | { readonly kind: "nameTaken"; readonly file: string }
  | { readonly kind: "tooMany" }
  | { readonly kind: "notAllowed" }
  | { readonly kind: "invalidResponse"; readonly message: string }
  | { readonly kind: "network"; readonly message: string }
  | { readonly kind: "integrity"; readonly file: string }
  | { readonly kind: "diskSpace"; readonly neededMb: number; readonly freeMb: number }
  | { readonly kind: "storage"; readonly message: string };

export function describeModsError(error: unknown): string {
  const known = error as ModsError;
  switch (known?.kind) {
    case "noModsForTarget":
      return "Esta versión no admite mods.";
    case "busy":
      return "Ahora no se puede: hay un juego abriéndose u otra operación en marcha. Para desactivar o quitar mods, cierra antes ese juego.";
    case "alreadyInstalled":
      return "Ese mod ya está instalado.";
    case "noCompatibleVersion":
      return `${known.name} no tiene versión de Fabric para esta versión de Minecraft.`;
    case "versionConflict":
      return `Hace falta otra versión de ${known.name} distinta de la instalada, así que no se añadió nada.`;
    case "incompatible":
      return `${known.name} declara que no funciona con ${known.with}, así que no se añadió nada.`;
    case "nameTaken":
      return `Ya hay un archivo llamado ${known.file} en la carpeta de mods. No se ha tocado.`;
    case "tooMany":
      return "Ese mod pide demasiadas dependencias.";
    case "notAllowed":
      return "El launcher no puede cambiar ese archivo.";
    case "invalidResponse":
      return `Modrinth respondió algo inesperado: ${known.message}`;
    case "network":
      return "No se pudo conectar con Modrinth. Comprueba tu conexión e inténtalo de nuevo.";
    case "integrity":
      return "Un archivo descargado no coincide con el que publica Modrinth, así que no se añadió nada.";
    case "diskSpace":
      return `No hay espacio suficiente: hacen falta ${known.neededMb} MB y hay ${known.freeMb} MB libres.`;
    case "storage":
      return `No se pudo escribir en la carpeta de mods: ${known.message}`;
    default:
      return "No se pudo completar la operación.";
  }
}

/** What to tell the player after adding; what needs their attention goes in the same sentence. */
export function describeAdded({ files, disabledDependencies, prereleases }: Added): string {
  const extra = files.length - 1;
  const parts = [
    extra === 0
      ? `Añadido ${files[0]}.`
      : `Añadido ${files[0]} y ${extra} ${extra === 1 ? "dependencia" : "dependencias"}.`,
  ];
  if (prereleases.length > 0) parts.push(`Sin versión estable, se usó una de prueba: ${prereleases.join(", ")}.`);
  if (disabledDependencies.length > 0) {
    parts.push(`Necesita mods que tienes desactivados: ${disabledDependencies.join(", ")}.`);
  }
  return parts.join(" ");
}

export function describeSource(mod: InstalledMod): string {
  const origin = {
    base: "Incluido en Orbit",
    modrinth: "Modrinth",
    pack: "Incluido en el modpack",
    local: "Local",
  }[mod.source];
  const notes = [mod.dependency ? "dependencia" : null, missingNote(mod)].filter((note) => note !== null);
  return [origin, ...notes].join(" · ");
}

function missingNote({ present, source }: InstalledMod): string | null {
  if (present) return null;
  return source === "base" ? "se descarga al jugar" : "falta el archivo";
}

/** An included mod counts before it is downloaded; any other counts while its file is there. */
const counts = (mod: InstalledMod) => mod.present || mod.source === "base";

export function installedProjects(mods: readonly InstalledMod[]): ReadonlySet<string> {
  return new Set(mods.filter(counts).flatMap((m) => (m.projectId === null ? [] : [m.projectId])));
}

export function installedEntry(mods: readonly InstalledMod[], projectId: string): InstalledMod | null {
  return mods.find((mod) => mod.projectId === projectId && counts(mod)) ?? null;
}

/** "1,2 M descargas". */
export function describeDownloads(downloads: number): string {
  const compact = new Intl.NumberFormat("es-ES", { notation: "compact", maximumFractionDigits: 1 });
  return `${compact.format(downloads)} descargas`;
}

/** A further page joins what is shown; a project that moved between pages is not listed twice. */
export function mergePages(shown: SearchPage, next: SearchPage): SearchPage {
  const known = new Set(shown.hits.map((hit) => hit.projectId));
  return {
    total: next.total,
    offset: next.offset,
    hits: [...shown.hits, ...next.hits.filter((hit) => !known.has(hit.projectId))],
  };
}

/** Tells whether an answer is still the one being waited for: only the latest request counts. */
export function createLatest(): () => () => boolean {
  let issued = 0;
  return () => {
    const ticket = ++issued;
    return () => ticket === issued;
  };
}
