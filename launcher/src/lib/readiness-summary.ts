import { describeExit, describeGameError, ISOLATION_NEEDS_ADMIN_STEP } from "./game-error";
import type { GameError, GameFailure, GameStatus, Readiness } from "./game-types";
import { packIdOf } from "./targets";

export type SummaryTone = "checking" | "ok" | "warning" | "error";

/** What the profile panel says about the local build and Java. */
export interface ReadinessSummary {
  readonly java: string;
  /** The two facts after Java: the local build and its age, or the version and whether it is downloaded. */
  readonly clientTerm: "Cliente" | "Versión";
  readonly client: string;
  readonly builtTerm: "Compilado" | "Archivos";
  /** `null` when there is no jar. */
  readonly builtAgo: string | null;
  readonly tone: SummaryTone;
  readonly label: string;
}

const SECONDS_PER_MINUTE = 60;
const SECONDS_PER_HOUR = 3600;
const SECONDS_PER_DAY = 86_400;
const RELATIVE = new Intl.RelativeTimeFormat("es", { numeric: "always" });
const NOT_KNOWN = "—";
const LOCAL_TERMS = { clientTerm: "Cliente", builtTerm: "Compilado" } as const;
const DOWNLOADED_TERMS = { clientTerm: "Versión", builtTerm: "Archivos" } as const;
const UNKNOWN_FACTS = { ...LOCAL_TERMS, java: NOT_KNOWN, client: NOT_KNOWN, builtAgo: null } as const;

export function summarizeReadiness(
  readiness: Readiness | null,
  error: GameFailure | null,
  nowSeconds: number,
): ReadinessSummary {
  if (readiness === null) {
    return error === null
      ? { ...UNKNOWN_FACTS, tone: "checking", label: "Comprobando los archivos…" }
      : { ...UNKNOWN_FACTS, tone: "error", label: "No se pudo comprobar el cliente" };
  }
  const { java, jar, problems, installed } = readiness;
  const javaFact = java === null ? "No encontrado" : javaLabel(java.version, java.vendor);
  // A modpack that is not there has no version, no files and no Java to speak of.
  if (installed === null && packIdOf(readiness.target) !== null) {
    const label = problems.length > 0 ? shortProblem(problems[0]) : "Modpack no disponible";
    return { ...UNKNOWN_FACTS, ...DOWNLOADED_TERMS, tone: "error", label };
  }
  if (installed !== null) {
    const facts = {
      ...DOWNLOADED_TERMS,
      java: javaFact,
      client: readiness.minecraft === null ? NOT_KNOWN : `Minecraft ${readiness.minecraft}`,
      builtAgo: installed ? "Descargados" : "Sin descargar",
    };
    if (problems.length > 0) return { ...facts, tone: "error", label: shortProblem(problems[0]) };
    return { ...facts, tone: "ok", label: installed ? "Listo para jugar" : "Listo para instalar" };
  }
  const shared = {
    ...LOCAL_TERMS,
    java: javaFact,
    client: jar === null ? "No compilado" : jarFileName(jar.path),
    builtAgo: jar === null ? null : formatBuiltAgo(jar.builtAt, nowSeconds),
  };
  if (problems.length > 0) return { ...shared, tone: "error", label: shortProblem(problems[0]) };
  if (jar !== null && jar.newerSources > 0) return { ...shared, tone: "warning", label: "Cliente desactualizado" };
  return { ...shared, tone: "ok", label: "Listo para jugar" };
}

function javaLabel(version: string, vendor: string | null): string {
  return vendor === null ? version : `${version} (${vendor})`;
}

function shortProblem(problem: GameError): string {
  switch (problem.kind) {
    case "javaNotFound":
      return `Falta Java ${problem.major}`;
    case "projectJarMissing":
      return "Falta compilar el cliente";
    case "classpathListMissing":
    case "filesMissing":
      return "Faltan archivos de Gradle";
    case "modpackUnavailable":
      return "Modpack no disponible";
    default:
      return describeGameError(problem).message;
  }
}

/** "hace 2 horas". Never the future: a clock that disagrees with the file's counts as just now. */
export function formatBuiltAgo(builtAtSeconds: number, nowSeconds: number): string {
  const elapsed = Math.max(0, nowSeconds - builtAtSeconds);
  if (elapsed < SECONDS_PER_MINUTE) return "hace un momento";
  if (elapsed < SECONDS_PER_HOUR) return RELATIVE.format(-Math.floor(elapsed / SECONDS_PER_MINUTE), "minute");
  if (elapsed < SECONDS_PER_DAY) return RELATIVE.format(-Math.floor(elapsed / SECONDS_PER_HOUR), "hour");
  return RELATIVE.format(-Math.floor(elapsed / SECONDS_PER_DAY), "day");
}

export function jarFileName(path: string): string {
  return path.split(/[\\/]/).pop() ?? path;
}

/** The file the game writes its own output to, with the separator the folder path already uses. */
export function latestLogPath(instanceDir: string): string {
  const separator = instanceDir.includes("\\") ? "\\" : "/";
  return `${instanceDir}${separator}logs${separator}latest.log`;
}

export interface GameNotice {
  readonly severity: "error" | "warning";
  readonly message: string;
  readonly next?: string;
  readonly detail?: string;
  /** How many other problems were left out of the message. */
  readonly more?: number;
  readonly action?: "viewLogs" | "prepareIsolation";
  /** Notices about the last launch can be closed; those about the current build go away once fixed. */
  readonly dismissible: boolean;
}

interface NoticeInput {
  readonly readiness: Readiness | null;
  /** Why no report could be had; only meaningful while `readiness` is `null`. */
  readonly readinessError: GameFailure | null;
  readonly launchError: GameFailure | null;
  readonly status: GameStatus;
  readonly exitDismissed: boolean;
}

/** The one thing worth telling the player above the tabs, or `null`. */
export function gameNotice({
  readiness,
  readinessError,
  launchError,
  status,
  exitDismissed,
}: NoticeInput): GameNotice | null {
  // A refusal that only repeats a lasting problem is left to that problem's own (unclosable) notice;
  // otherwise closing it would just bring the same text back.
  const repeatsAProblem =
    launchError !== null && readiness !== null && readiness.problems.some((problem) => problem.kind === launchError.kind);
  if (launchError !== null && !repeatsAProblem) {
    const view = describeGameError(launchError);
    const needsSetup = launchError.kind === "isolation" && launchError.step === ISOLATION_NEEDS_ADMIN_STEP;
    const action = needsSetup ? ("prepareIsolation" as const) : undefined;
    return { severity: "error", message: view.message, next: view.next, detail: view.detail, action, dismissible: true };
  }
  const exit = exitDismissed ? null : describeExit(status);
  if (exit !== null) {
    const logFile = readiness === null ? undefined : `Registro del juego: ${latestLogPath(readiness.instanceDir)}`;
    return { severity: "error", message: exit.message, next: exit.next, detail: logFile, action: "viewLogs", dismissible: true };
  }
  if (status.state === "starting" || status.state === "running") return null;
  if (readiness === null) {
    if (readinessError === null) return null;
    const view = describeGameError(readinessError);
    return { severity: "error", message: view.message, next: view.next, detail: view.detail, dismissible: false };
  }
  if (readiness.problems.length > 0) {
    const view = describeGameError(readiness.problems[0]);
    const more = readiness.problems.length - 1;
    return {
      severity: "error",
      message: view.message,
      next: view.next,
      detail: view.detail,
      more: more > 0 ? more : undefined,
      dismissible: false,
    };
  }
  return staleNotice(readiness);
}

function staleNotice({ jar }: Readiness): GameNotice | null {
  if (jar === null || jar.newerSources === 0) return null;
  const files = jar.newerSources === 1 ? "archivo" : "archivos";
  return {
    severity: "warning",
    message: `El cliente compilado es anterior a ${jar.newerSources} ${files} del código. Si no lo recompilas, jugarás con una versión antigua.`,
    next: "Ejecuta «gradlew remapJar» en la carpeta mod/legacy para actualizarlo.",
    detail: jar.newestSource === null ? undefined : `Último cambio: ${jar.newestSource}`,
    dismissible: false,
  };
}
