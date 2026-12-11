import { describeAuthError } from "./auth-error";
import { describeIssue } from "./extra-args";
import type { GameError, GameErrorKind, GameFailure, GameStatus } from "./game-types";
import type { RecordError } from "./packs";

export interface GameErrorView {
  /** What happened, written for the player. */
  readonly message: string;
  /** What to do about it. */
  readonly next?: string;
  /** The backend's technical text, small, so it can be pasted into a bug report. */
  readonly detail?: string;
  /** The launch changed what the account list should say (a login that Microsoft revoked). */
  readonly refreshAccounts?: boolean;
}

/** Every kind the backend can send; typing it as a full record fails to compile when `GameError` gains one. */
const KIND_TABLE: Readonly<Record<GameErrorKind, true>> = {
  javaNotFound: true,
  downloadFailed: true,
  downloadCorrupt: true,
  versionMetadata: true,
  diskSpace: true,
  installCancelled: true,
  projectJarMissing: true,
  clientUnavailable: true,
  classpathListMissing: true,
  filesMissing: true,
  invalidJvmArgs: true,
  memoryOutOfRange: true,
  invalidSession: true,
  session: true,
  alreadyRunning: true,
  importInProgress: true,
  instance: true,
  spawn: true,
  isolation: true,
  modpackUnavailable: true,
};
const KNOWN_KINDS: ReadonlySet<string> = new Set(Object.keys(KIND_TABLE));

/** Rust accepts 1 to 64 GB (the slider offers less). Same bounds as `MIN_MEMORY_GB`/`MAX_MEMORY_GB`. */
const MEMORY_RANGE_TEXT = "entre 1 y 64 GB";
/** A game that dies this fast never got going: the cause is almost always the setup, not the game. */
const QUICK_CRASH_SECONDS = 20;
const SECONDS_PER_MINUTE = 60;
const MINUTES_PER_HOUR = 60;
/** The step of an `isolation` error that the administrator setup fixes (`NEEDS_ADMIN_STEP`). */
export const ISOLATION_NEEDS_ADMIN_STEP = "admin";
/** The step of an `isolation` error for an instance that ran isolated (`WAS_ISOLATED_STEP`). */
const ISOLATION_WAS_ISOLATED_STEP = "was isolated";

function isolationProblem(step: string): Omit<GameErrorView, "detail"> {
  switch (step) {
    case ISOLATION_NEEDS_ADMIN_STEP:
      return {
        message: "El aislamiento no está preparado en este PC.",
        next: "Prepáralo con el botón de abajo (Windows pedirá permiso de administrador) y vuelve a pulsar Jugar. Para jugar sin aislar, desactívalo en Ajustes › Seguridad.",
      };
    case ISOLATION_WAS_ISOLATED_STEP:
      return {
        message: "Este juego ya se ejecutó aislado y no hay un ajuste guardado para iniciarlo sin aislar.",
        next: "Elige en Ajustes › Seguridad si quieres aislarlo. Sus mods pudieron cambiar archivos de su carpeta.",
      };
    default:
      return {
        message: "No se pudo aislar el juego, así que no se inició.",
        next: "Si quieres jugar sin aislamiento, desactívalo en Ajustes › Seguridad.",
      };
  }
}

const PACK_PROBLEMS: Readonly<Record<RecordError, GameErrorView>> = {
  missing: {
    message: "Ese modpack ya no está instalado.",
    next: "Elige otro en la pantalla Jugar o vuelve a instalarlo.",
  },
  corrupt: {
    message: "La ficha del modpack estaba dañada y se apartó.",
    next: "Quítalo en Gestionar modpacks y vuelve a instalarlo: sus mundos y capturas se conservan.",
  },
  newerSchema: { message: "Este modpack lo instaló un launcher más nuevo.", next: "Actualiza el launcher." },
  unreadable: {
    message: "No se pudo leer la ficha del modpack.",
    next: "Comprueba que ningún programa la tenga abierta y vuelve a intentarlo.",
  },
};

/** Turns whatever a rejected `invoke` carries into a `GameFailure`. Tauri reports IPC failures as strings. */
export function toGameError(raw: unknown): GameFailure {
  if (isGameError(raw)) return raw;
  if (raw instanceof Error) return { kind: "unknown", message: raw.message };
  if (typeof raw === "string") return { kind: "unknown", message: raw };
  return { kind: "unknown", message: "Respuesta desconocida del launcher" };
}

function isGameError(value: unknown): value is GameError {
  if (typeof value !== "object" || value === null || !("kind" in value)) return false;
  return typeof value.kind === "string" && KNOWN_KINDS.has(value.kind);
}

export function describeGameError(failure: GameFailure): GameErrorView {
  switch (failure.kind) {
    case "javaNotFound":
      return {
        message: `No se encontró Java ${failure.major} en este equipo.`,
        next: `Instala Java ${failure.major} (Corretto o Temurin) o indica su ruta en la variable de entorno PVPCLIENT_JAVA y reinicia el launcher. Esta versión solo funciona con Java ${failure.major}.`,
      };
    case "downloadFailed":
      return {
        message: "No se pudo descargar el juego.",
        next: "Comprueba tu conexión y pulsa Jugar otra vez: lo ya descargado se conserva.",
        detail: `${failure.url}: ${failure.message}`,
      };
    case "downloadCorrupt":
      return {
        message: "Un archivo descargado no coincide con el que publica Mojang, así que se descartó.",
        next: "Pulsa Jugar para descargarlo de nuevo. Si se repite, revisa tu red, tu proxy o tu antivirus.",
        detail: failure.file,
      };
    case "versionMetadata":
      return {
        message: "La información de la versión no tiene la forma que el launcher espera.",
        next: "Actualiza el launcher.",
        detail: failure.message,
      };
    case "diskSpace":
      return {
        message: "No hay espacio suficiente en el disco para instalar la versión.",
        next: `Hacen falta ${failure.neededMb} MB libres y hay ${failure.freeMb} MB. Libera espacio y pulsa Jugar otra vez.`,
      };
    case "installCancelled":
      return { message: "Se canceló la descarga." };
    case "projectJarMissing":
      return {
        message: "Todavía no hay un cliente compilado para iniciar.",
        next: `Ejecuta «gradlew remapJar» en la carpeta mod/legacy del proyecto. El launcher busca el jar en ${failure.libsDir}.`,
      };
    case "clientUnavailable":
      return {
        message: "No se pudo descargar el cliente Orbit.",
        next: "Comprueba la conexión a internet y pulsa Jugar otra vez.",
        detail: failure.message,
      };
    case "classpathListMissing":
      return {
        message: "Faltan las dependencias que Gradle prepara para el juego.",
        next: "Ejecuta «gradlew remapJar» una vez en la carpeta mod/legacy del proyecto para generarlas.",
        detail: failure.path,
      };
    case "filesMissing":
      return {
        message: "Faltan archivos de Minecraft en la caché de Gradle.",
        next: "Ejecuta «gradlew runClient» una vez en la carpeta mod/legacy del proyecto para que se descarguen.",
        detail: `${failure.what}: ${failure.path}`,
      };
    case "invalidJvmArgs":
      return {
        message: describeIssue(failure.code, failure.arg ?? undefined),
        next: "Corrígelo en la pestaña Java.",
      };
    case "memoryOutOfRange":
      return {
        message: `La memoria elegida (${failure.gb} GB) no es válida: debe estar ${MEMORY_RANGE_TEXT}.`,
        next: "Cámbiala en la pestaña Java.",
      };
    case "invalidSession":
      return {
        message: "Los datos de la cuenta no tienen el formato que acepta el juego.",
        next: "Quita la cuenta y vuelve a iniciar sesión con ella.",
        detail: failure.field,
      };
    case "session": {
      const auth = describeAuthError(failure.error);
      const revoked = failure.error.kind === "signInRequired" || failure.error.kind === "accountNotFound";
      return { message: auth.message, detail: auth.detail, refreshAccounts: revoked };
    }
    case "alreadyRunning":
      return { message: "El juego ya se está iniciando o está en marcha." };
    case "importInProgress":
      return {
        message: "Se están cambiando archivos del juego (una importación o los mods).",
        next: "Vuelve a pulsar Jugar cuando termine.",
      };
    case "instance":
      return {
        message: "No se pudo preparar la carpeta del juego.",
        next: "Comprueba que hay espacio en el disco y permisos de escritura.",
        detail: failure.message,
      };
    case "spawn":
      return {
        message: "No se pudo iniciar Java.",
        next: "Comprueba que la instalación de Java 21 está completa.",
        detail: failure.message,
      };
    case "isolation":
      return { ...isolationProblem(failure.step), detail: failure.message };
    case "modpackUnavailable":
      return PACK_PROBLEMS[failure.problem];
    case "unknown":
      return { message: "Error interno del launcher. Inténtalo de nuevo.", detail: failure.message };
  }
}

/** What to tell the player about a game that ended. `null` when it ended normally. */
export function describeExit(status: GameStatus): GameErrorView | null {
  if (status.state !== "exited" || !status.crashed) return null;
  const code = status.code === null ? "" : ` (código ${status.code})`;
  if (status.ranSeconds < QUICK_CRASH_SECONDS) {
    return {
      message: `El juego se cerró con un error${code} a los ${formatDuration(status.ranSeconds)} de arrancar.`,
      next: "Suele ser un problema de Java, de la memoria asignada o de los argumentos de la pestaña Java. Los registros dicen cuál.",
    };
  }
  return {
    message: `El juego se cerró con un error${code} tras ${formatDuration(status.ranSeconds)}.`,
    next: "Revisa los registros para ver la causa.",
  };
}

/** "45 s", "2 min", "1 h 5 min". */
export function formatDuration(seconds: number): string {
  if (seconds < SECONDS_PER_MINUTE) return `${seconds} s`;
  const minutes = Math.floor(seconds / SECONDS_PER_MINUTE);
  if (minutes < MINUTES_PER_HOUR) return `${minutes} min`;
  const hours = Math.floor(minutes / MINUTES_PER_HOUR);
  const rest = minutes % MINUTES_PER_HOUR;
  return rest === 0 ? `${hours} h` : `${hours} h ${rest} min`;
}
