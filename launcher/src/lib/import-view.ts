import type { ImportError, ImportFailure, ImportReport, LauncherKind } from "./import-types";

export const LAUNCHER_LABEL: Readonly<Record<LauncherKind, string>> = {
  vanilla: "Launcher de Minecraft",
  prism: "Prism Launcher",
  multiMc: "MultiMC",
  polyMc: "PolyMC",
  curseForge: "CurseForge",
  modrinth: "Modrinth",
  lunar: "Lunar Client",
  feather: "Feather",
  badlion: "Badlion Client",
};

const KIB = 1024;
const MIB = KIB * KIB;
const GIB = MIB * KIB;
/** Below this many megabytes a decimal still tells sizes apart. */
const DECIMAL_BELOW_MB = 10;

/** A pack's file name without Minecraft's colour codes, the extension or the padding used to sort it first. */
export function displayPackName(fileName: string): string {
  const readable = fileName
    .replace(/§./g, "")
    .replace(/\.zip$/i, "")
    .replace(/\s+/g, " ")
    .trim();
  return readable === "" ? fileName : readable;
}

export function formatBytes(bytes: number): string {
  const format = (value: number, decimals: number) =>
    value.toLocaleString("es", { maximumFractionDigits: decimals });
  if (bytes >= GIB) return `${format(bytes / GIB, 1)} GB`;
  if (bytes >= MIB) return `${format(bytes / MIB, bytes < DECIMAL_BELOW_MB * MIB ? 1 : 0)} MB`;
  return `${format(Math.ceil(bytes / KIB), 0)} KB`;
}

export function reportLines(report: ImportReport): readonly string[] {
  const lines: string[] = [];
  if (report.controlsImported) lines.push("Controles importados.");
  if (report.optionsImported) {
    lines.push("Ajustes del juego importados.");
    lines.push(
      report.selectedPacksApplied
        ? "El resource pack activo es ahora el del origen."
        : "El resource pack activo no ha cambiado.",
    );
  }
  if (report.serversAdded > 0) {
    lines.push(report.serversAdded === 1 ? "1 servidor añadido." : `${report.serversAdded} servidores añadidos.`);
  }
  if (report.packsCopied > 0) {
    lines.push(
      report.packsCopied === 1 ? "1 resource pack copiado." : `${report.packsCopied} resource packs copiados.`,
    );
  }
  if (report.packsSkipped > 0) {
    lines.push(
      report.packsSkipped === 1
        ? "1 ya estaba y no se ha tocado."
        : `${report.packsSkipped} ya estaban y no se han tocado.`,
    );
  }
  return lines.length === 0 ? ["No había nada nuevo que importar."] : lines;
}

/** Typing it as a full record fails to compile when `ImportError` gains a kind. */
const KIND_TABLE: Readonly<Record<ImportError["kind"], true>> = {
  nothingSelected: true,
  sourceNotFound: true,
  packNotFound: true,
  settingsUnavailable: true,
  invalidServers: true,
  gameRunning: true,
  busy: true,
  io: true,
};
const KNOWN_KINDS: ReadonlySet<string> = new Set(Object.keys(KIND_TABLE));

function isImportError(value: unknown): value is ImportError {
  if (typeof value !== "object" || value === null || !("kind" in value)) return false;
  return typeof value.kind === "string" && KNOWN_KINDS.has(value.kind);
}

/** Turns whatever a rejected `invoke` carries into an `ImportFailure`. */
export function toImportError(raw: unknown): ImportFailure {
  if (isImportError(raw)) return raw;
  if (raw instanceof Error) return { kind: "unknown", message: raw.message };
  if (typeof raw === "string") return { kind: "unknown", message: raw };
  return { kind: "unknown", message: "Respuesta desconocida del launcher" };
}

export interface ImportErrorView {
  readonly message: string;
  /** The backend's technical text, small, so it can be pasted into a bug report. */
  readonly detail?: string;
}

export function describeImportError(failure: ImportFailure): ImportErrorView {
  switch (failure.kind) {
    case "nothingSelected":
      return { message: "Elige al menos una cosa para importar." };
    case "sourceNotFound":
      return { message: "Esa carpeta ya no está. Vuelve a buscar." };
    case "packNotFound":
      return { message: `«${displayPackName(failure.name)}» ya no está en el origen. Vuelve a buscar.` };
    case "settingsUnavailable":
      return { message: "Los ajustes de ese origen ya no están en el formato de la 1.8." };
    case "invalidServers":
      return {
        message:
          failure.which === "instance"
            ? "No se puede leer la lista de servidores del cliente, así que no se ha cambiado nada."
            : "No se puede leer la lista de servidores del origen. No se ha cambiado nada.",
      };
    case "gameRunning":
      return { message: "Cierra el juego antes de importar: al salir sobrescribe sus ajustes." };
    case "busy":
      return { message: "Ya hay una importación en marcha." };
    case "io":
      return { message: "No se pudo completar la importación. Comprueba el espacio en disco y los permisos.", detail: failure.message };
    case "unknown":
      return { message: "Error interno del launcher. Inténtalo de nuevo.", detail: failure.message };
  }
}
