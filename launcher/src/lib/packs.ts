/**
 * Modpacks as the window sees them. The shapes are asserted in `src-tauri/tests/game_wire.rs`;
 * everything that comes from Modrinth or from a pack is shown as plain text.
 */

/** Why an installed pack cannot be played. */
export type RecordError = "missing" | "corrupt" | "newerSchema" | "unreadable";

export interface PackSummary {
  /** The Modrinth project: the pack is chosen as `pack:<id>`. */
  readonly id: string;
  readonly name: string | null;
  readonly versionNumber: string | null;
  readonly minecraft: string | null;
  readonly iconUrl: string | null;
  /** With a problem, the other fields are `null`. */
  readonly problem: RecordError | null;
}

export interface PackInstalled {
  readonly pack: PackSummary;
  readonly skippedFiles: number;
}

export interface PackRemoved {
  /** Where the worlds and screenshots are now, if there were any. */
  readonly keptDir: string | null;
}

export type PackStage = "pack" | "files" | "extracting";

export interface PackProgress {
  readonly stage: PackStage;
  readonly doneBytes: number;
  readonly totalBytes: number;
}

export type PackError =
  | { readonly kind: "busy" }
  | { readonly kind: "alreadyInstalled" }
  | { readonly kind: "folderInTheWay"; readonly folder: string }
  | { readonly kind: "notInstalled" }
  | { readonly kind: "gameRunning" }
  | { readonly kind: "leftInKept"; readonly keptDir: string }
  | { readonly kind: "linkedIntoPack"; readonly path: string }
  | { readonly kind: "newerLauncher" }
  | { readonly kind: "removeDenied"; readonly message: string }
  | { readonly kind: "unsupportedMinecraft"; readonly minecraft: string }
  | { readonly kind: "noCompatibleVersion" }
  | { readonly kind: "javaNotFound"; readonly major: number }
  | { readonly kind: "cancelled" }
  | { readonly kind: "invalidPack"; readonly message: string }
  | { readonly kind: "tooLarge" }
  | { readonly kind: "invalidResponse"; readonly message: string }
  | { readonly kind: "network"; readonly url: string; readonly message: string }
  | { readonly kind: "integrity"; readonly file: string }
  | { readonly kind: "diskSpace"; readonly neededMb: number; readonly freeMb: number }
  | { readonly kind: "publishDenied"; readonly message: string }
  | { readonly kind: "storage"; readonly message: string };

const BYTES_PER_MB = 1024 * 1024;

export function packName(pack: PackSummary): string {
  return pack.name ?? `Modpack dañado (${pack.id})`;
}

export function playablePacks(packs: readonly PackSummary[]): readonly PackSummary[] {
  return packs.filter((pack) => pack.problem === null);
}

export function describePackProblem(problem: RecordError): string {
  switch (problem) {
    case "missing":
      return "A la carpeta le falta la ficha del modpack.";
    case "corrupt":
      return "La ficha del modpack está dañada.";
    case "newerSchema":
      return "Lo instaló un launcher más nuevo: actualiza el launcher.";
    case "unreadable":
      return "No se puede leer la ficha del modpack.";
  }
}

const STAGE_LABEL: Readonly<Record<PackStage, string>> = {
  pack: "Descargando el modpack…",
  files: "Descargando archivos…",
  extracting: "Extrayendo…",
};

export function describePackProgress(progress: PackProgress | null): string {
  if (progress === null) return "Preparando…";
  const { stage, doneBytes, totalBytes } = progress;
  const megabytes = (bytes: number) => Math.round(bytes / BYTES_PER_MB);
  if (stage === "extracting" || totalBytes === 0) return STAGE_LABEL[stage];
  return `${STAGE_LABEL[stage]} ${megabytes(doneBytes)} de ${megabytes(totalBytes)} MB`;
}

export function describeInstalled({ pack, skippedFiles }: PackInstalled): string {
  const installed = `Instalado ${packName(pack)}.`;
  if (skippedFiles === 0) return installed;
  const skipped = skippedFiles === 1 ? "Se omitió 1 archivo" : `Se omitieron ${skippedFiles} archivos`;
  return `${installed} ${skipped} del pack que no se instala${skippedFiles === 1 ? "" : "n"} en el juego.`;
}

export function describePackError(error: unknown): string {
  const known = error as PackError;
  switch (known?.kind) {
    case "busy":
      return "Ya se está instalando un modpack. Espera a que termine.";
    case "alreadyInstalled":
      return "Ese modpack ya está instalado.";
    case "folderInTheWay":
      return `Ya hay una carpeta en ${known.folder} que no es de este modpack. No se ha tocado.`;
    case "notInstalled":
      return "Ese modpack ya no está instalado.";
    case "gameRunning":
      return "Cierra el juego o espera a que termine otra operación para quitar el modpack.";
    case "leftInKept":
      return `No se pudo quitar el modpack y parte de tus mundos y capturas no volvió a su sitio. No se han borrado: están en ${known.keptDir}`;
    case "linkedIntoPack":
      return `${known.path} es un enlace a otra carpeta de este mismo modpack, que se borraría. Mueve esa carpeta fuera y vuelve a intentarlo. No se ha borrado nada.`;
    case "newerLauncher":
      return "Lo instaló un launcher más nuevo. Actualiza el launcher para quitarlo.";
    case "removeDenied":
      return "Algún programa tiene abierto un archivo del modpack. No se ha borrado nada: ciérralo e inténtalo de nuevo.";
    case "unsupportedMinecraft":
      return `El launcher no instala modpacks para Minecraft ${known.minecraft}.`;
    case "noCompatibleVersion":
      return "Ese modpack no tiene versión de Fabric para esta versión de Minecraft.";
    case "javaNotFound":
      return `No se encontró Java ${known.major}, que este modpack necesita. Instálalo e inténtalo de nuevo.`;
    case "cancelled":
      return "Instalación cancelada.";
    case "invalidPack":
      return `El modpack se rechazó y no se instaló: ${known.message}`;
    case "tooLarge":
      return "El modpack es más grande de lo que acepta el launcher.";
    case "invalidResponse":
      return `Modrinth o Fabric respondieron algo inesperado: ${known.message}`;
    case "network":
      return "No se pudo descargar. Comprueba tu conexión e inténtalo de nuevo.";
    case "integrity":
      return "Un archivo descargado no coincide con el publicado, así que no se instaló nada.";
    case "diskSpace":
      return `No hay espacio suficiente: hacen falta ${known.neededMb} MB y hay ${known.freeMb} MB libres.`;
    case "publishDenied":
      return "Windows no dejó poner la carpeta en su sitio (suele ser el antivirus). Inténtalo de nuevo.";
    case "storage":
      return `No se pudo escribir en el disco: ${known.message}`;
    default:
      return "No se pudo completar la operación.";
  }
}
