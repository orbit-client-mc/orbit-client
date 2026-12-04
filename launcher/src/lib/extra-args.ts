import { PRESET_GC_FLAG } from "@/data/jvm-docs";
import type { GcPreset } from "./types";

export type IssueSeverity = "error" | "warning";

/**
 * Why an argument is refused. The same codes come back from the launcher (Rust) when a launch is
 * rejected, and `fixtures/jvm-extra-args.json` keeps both implementations in step, so the editor
 * never says "sin errores" about text the launcher will refuse.
 */
export type IssueCode =
  | "unterminatedQuote"
  | "notAnOption"
  | "classpath"
  | "modules"
  | "agent"
  | "execution"
  | "gameLogin"
  | "property"
  | "collectorConflict"
  | "controlChar"
  | "nonAscii"
  | "gradleProperty"
  | "notAllowed"
  | "tooLong"
  | "heapSize";

export interface ArgIssue {
  readonly severity: IssueSeverity;
  readonly code: IssueCode;
  /** The argument the issue is about; absent for problems with the text as a whole. */
  readonly arg?: string;
  /** Written for the player: what is wrong and what to do about it. */
  readonly message: string;
}

export interface ParsedExtraArgs {
  readonly args: readonly string[];
  readonly issues: readonly ArgIssue[];
}

export const MAX_EXTRA_ARGS_CHARS = 4096;

/** Player-facing wording for each code. `arg` is absent for problems with the text as a whole. */
export function describeIssue(code: IssueCode, arg?: string): string {
  switch (code) {
    case "unterminatedQuote":
      return 'Falta cerrar unas comillas ("). Cierra o quita las comillas.';
    case "notAnOption":
      return `«${arg}» no empieza por un guion. Los argumentos de la JVM empiezan por «-», por ejemplo -Xss1M.`;
    case "classpath":
      return `${arg} no se puede usar: el launcher monta el classpath del juego y con este argumento no arrancaría.`;
    case "modules":
      return `${arg} cambiaría los módulos o la clase principal de Java y el juego no arrancaría. El launcher no lo permite.`;
    case "agent":
      return `${arg} carga código externo dentro del juego (un agente). Por seguridad el launcher no lo permite.`;
    case "execution":
      return `${arg} puede ejecutar comandos o cargar ficheros de opciones cuando Java falla. Por seguridad el launcher no lo permite.`;
    case "gameLogin":
      return "Activaría el inicio de sesión interno del juego y pisaría la sesión de tu cuenta del launcher. Quítalo.";
    case "property":
      return `${arg} cambia una propiedad interna del cliente, del loader o de Java que el launcher controla. No se permite.`;
    case "collectorConflict":
      return `${arg} elige otro recolector, pero arriba ya hay uno seleccionado. Con dos a la vez Java no arranca. Cambia el recolector arriba en vez de añadirlo aquí.`;
    case "controlChar":
      return `${arg} contiene un carácter de control invisible. Bórralo y vuelve a escribir el argumento.`;
    case "nonAscii":
      return `${arg} tiene caracteres que no son ASCII (letras de ancho completo, comillas tipográficas…). Windows los convertiría en otros al arrancar Java. Escríbelo con caracteres normales.`;
    case "gradleProperty":
      return `${arg} es una propiedad de Gradle (-P), no una opción de Java. Aquí van opciones de la JVM: para un pack de shaders usa -Dpvpclient.shaderpack=nombre.zip, y -Dpvpclient.gputimers=true para los temporizadores de GPU.`;
    case "notAllowed":
      return `${arg} no está entre las opciones que el launcher deja pasar: memoria, recolector y ajustes de rendimiento, además de los de shaders. La lista es corta a propósito: otras opciones pueden escribir ficheros o sacar tu sesión del juego.`;
    case "tooLong":
      return `El texto es demasiado largo (máximo ${MAX_EXTRA_ARGS_CHARS} caracteres).`;
    case "heapSize":
      return `${arg} cambia la memoria, que ya controlas arriba. Como va al final, ganaría al valor del control de Memoria.`;
  }
}

/** `-XX:` switches that are safe to flip: memory and collector tuning, nothing that writes files or runs commands. */
const BOOL_FLAGS: ReadonlySet<string> = new Set([
  "AlwaysPreTouch",
  "DisableExplicitGC",
  "ParallelRefProcEnabled",
  "UseStringDeduplication",
  "UseCompressedOops",
  "UseTransparentHugePages",
  "UseLargePages",
  "UseNUMA",
  "ZGenerational",
  "UnlockExperimentalVMOptions",
]);
const COLLECTOR_FLAGS: ReadonlySet<string> = new Set([
  "UseSerialGC",
  "UseParallelGC",
  "UseG1GC",
  "UseZGC",
  "UseShenandoahGC",
]);
/** `-XX:Name=<number or size>`. The heap ones only warn: the memory setting is what controls them. */
const VALUE_FLAGS: ReadonlySet<string> = new Set([
  "MaxGCPauseMillis",
  "G1HeapRegionSize",
  "G1NewSizePercent",
  "G1MaxNewSizePercent",
  "G1ReservePercent",
  "G1HeapWastePercent",
  "G1MixedGCCountTarget",
  "InitiatingHeapOccupancyPercent",
  "ParallelGCThreads",
  "ConcGCThreads",
  "ReservedCodeCacheSize",
  "MetaspaceSize",
  "MaxMetaspaceSize",
  "SoftMaxHeapSize",
  "ZCollectionInterval",
  "ZAllocationSpikeTolerance",
  "InitialHeapSize",
  "MaxHeapSize",
  "MinRAMPercentage",
  "MaxRAMPercentage",
  "InitialRAMPercentage",
]);
/** The only `-D` keys that pass; the two `pvpclient.` ones are what `-Pshaderpack` and `-Pgputimers` become in Gradle. */
const ALLOWED_PROPERTIES: ReadonlySet<string> = new Set([
  "file.encoding",
  "user.language",
  "user.country",
  "pvpclient.shaderpack",
  "pvpclient.gputimers",
]);
const SIZE_PREFIXES = ["-Xss", "-Xmn", "-Xms", "-Xmx"];
const QUANTITY = /^\d+(\.\d+)?[kKmMgG]?$/;
const MODULE_ACCESS = /^--add-(opens|exports)=[A-Za-z0-9._]{1,64}\/[A-Za-z0-9._]{1,128}=ALL-UNNAMED$/;
const SHADER_PACK_NAME_CHARS = "._ ()[]+-";
const MAX_SHADER_PACK_NAME = 100;
const NOT_PRINTABLE_ASCII = /[^\x20-\x7e]/;

const HEAP_ARG = /^(-Xm[sx]|-XX:(Initial|Max)HeapSize=|-XX:(Min|Max|Initial)RAMPercentage=)/;
const COLLECTOR_ARG = /^-XX:\+Use\w*GC$/;
const CONTROL_CHAR = /\p{Cc}/u;

const CLASSPATH_EXACT: ReadonlySet<string> = new Set(["-cp", "-classpath", "-jar"]);
const MODULE_EXACT: ReadonlySet<string> = new Set(["-p", "-m"]);
const MODULE_LONG = ["--module-path", "--module", "--add-modules", "--patch-module", "--upgrade-module-path"];
const AGENT_PREFIXES = ["-javaagent", "-agentlib:", "-agentpath:", "-Xrun"];
const AGENT_EXACT: ReadonlySet<string> = new Set(["-Xdebug", "-Xnoagent"]);
const EXECUTION_FLAGS: ReadonlySet<string> = new Set([
  "OnError",
  "OnOutOfMemoryError",
  "VMOptionsFile",
  "Flags",
  "UnlockDiagnosticVMOptions",
  "SharedArchiveFile",
  "ArchiveClassesAtExit",
]);
const PROPERTY_EXACT: ReadonlySet<string> = new Set([
  "java.library.path",
  "java.ext.dirs",
  "java.endorsed.dirs",
  "user.dir",
  "log4j.configurationFile",
  "log4j2.configurationFile",
  "log4j.configurationFactory",
  "log4j2.configurationFactory",
]);
const PROPERTY_PREFIXES = ["pvpclient.", "fabric.", "com.sun.management.", "java.security.", "jdk.", "sun.boot.", "org.lwjgl."];

/**
 * Splits the text into arguments: whitespace separates them, double quotes keep spaces together
 * (and are dropped), and every line is tokenized on its own, so a quote never spans a line break.
 */
export function tokenize(text: string): { tokens: string[]; unterminatedQuote: boolean } {
  const tokens: string[] = [];
  let unterminatedQuote = false;
  for (const line of text.split(/\r\n|\r|\n/)) {
    const result = tokenizeLine(line);
    tokens.push(...result.tokens);
    unterminatedQuote = unterminatedQuote || result.unterminatedQuote;
  }
  return { tokens, unterminatedQuote };
}

function tokenizeLine(line: string): { tokens: string[]; unterminatedQuote: boolean } {
  const tokens: string[] = [];
  let current = "";
  let started = false;
  let inQuotes = false;
  for (const char of line) {
    if (char === '"') {
      inQuotes = !inQuotes;
      started = true;
    } else if (!inQuotes && /\s/.test(char)) {
      if (started) tokens.push(current);
      current = "";
      started = false;
    } else {
      current += char;
      started = true;
    }
  }
  if (started) tokens.push(current);
  return { tokens, unterminatedQuote: inQuotes };
}

function issue(severity: IssueSeverity, code: IssueCode, arg?: string): ArgIssue {
  return arg === undefined
    ? { severity, code, message: describeIssue(code) }
    : { severity, code, arg, message: describeIssue(code, arg) };
}

export function parseExtraArgs(text: string, gc: GcPreset): ParsedExtraArgs {
  if ([...text].length > MAX_EXTRA_ARGS_CHARS) {
    return { args: [], issues: [issue("error", "tooLong")] };
  }
  const { tokens, unterminatedQuote } = tokenize(text);
  const issues: ArgIssue[] = unterminatedQuote ? [issue("error", "unterminatedQuote")] : [];
  for (const arg of tokens) {
    const found = classify(arg, gc);
    if (found !== null) issues.push(issue(found.severity, found.code, arg));
  }
  return { args: tokens, issues };
}

export function hasBlockingIssue(parsed: ParsedExtraArgs): boolean {
  return parsed.issues.some((entry) => entry.severity === "error");
}

/** `--name` or `--name=value`. */
function isLongOption(arg: string, name: string): boolean {
  return arg === name || arg.startsWith(`${name}=`);
}

function classify(arg: string, gc: GcPreset): { severity: IssueSeverity; code: IssueCode } | null {
  const error = (code: IssueCode) => ({ severity: "error" as const, code });
  if (CONTROL_CHAR.test(arg)) return error("controlChar");
  if (NOT_PRINTABLE_ASCII.test(arg)) return error("nonAscii");
  if (!arg.startsWith("-")) return error("notAnOption");
  if (arg.startsWith("-P")) return error("gradleProperty");
  if (CLASSPATH_EXACT.has(arg) || isLongOption(arg, "--class-path") || arg.startsWith("-Xbootclasspath")) {
    return error("classpath");
  }
  if (MODULE_EXACT.has(arg) || MODULE_LONG.some((name) => isLongOption(arg, name))) return error("modules");
  if (AGENT_EXACT.has(arg) || AGENT_PREFIXES.some((prefix) => arg.startsWith(prefix))) return error("agent");
  if (arg.startsWith("-XX:") && isExecutionFlag(arg.slice(4))) return error("execution");
  if (arg.startsWith("-D")) {
    const code = propertyIssue(arg.slice(2));
    if (code !== null) return error(code);
  }
  if (!isAllowed(arg)) return error("notAllowed");
  if (HEAP_ARG.test(arg)) return { severity: "warning", code: "heapSize" };
  const presetFlag = PRESET_GC_FLAG[gc];
  if (COLLECTOR_ARG.test(arg) && presetFlag !== null && arg !== presetFlag) return error("collectorConflict");
  return null;
}

/** `rest` is what follows `-XX:`, for example `+UnlockDiagnosticVMOptions` or `OnError=calc`. */
function isExecutionFlag(rest: string): boolean {
  const name = rest.replace(/^[+-]+/, "").split("=")[0] ?? "";
  return EXECUTION_FLAGS.has(name);
}

/** System properties that change what code runs or where it comes from. `rest` follows `-D`. */
function propertyIssue(rest: string): IssueCode | null {
  const key = rest.split("=")[0] ?? "";
  if (key.startsWith("pvpclient.msaClientId")) return "gameLogin";
  if (ALLOWED_PROPERTIES.has(key)) return null;
  if (key === "java.class.path" || key === "java.system.class.loader") return "classpath";
  return PROPERTY_EXACT.has(key) || PROPERTY_PREFIXES.some((prefix) => key.startsWith(prefix)) ? "property" : null;
}

/** The option shapes the launcher passes through. Everything else is refused; the Rust side is the authority. */
function isAllowed(arg: string): boolean {
  const sizePrefix = SIZE_PREFIXES.find((prefix) => arg.startsWith(prefix));
  if (sizePrefix !== undefined) return QUANTITY.test(arg.slice(sizePrefix.length));
  if (arg.startsWith("-XX:")) return isAllowedXx(arg.slice(4));
  if (arg.startsWith("-D")) return isAllowedProperty(arg.slice(2));
  return MODULE_ACCESS.test(arg);
}

/** `rest` follows `-XX:`. */
function isAllowedXx(rest: string): boolean {
  if (rest.startsWith("+")) return BOOL_FLAGS.has(rest.slice(1)) || COLLECTOR_FLAGS.has(rest.slice(1));
  if (rest.startsWith("-")) return BOOL_FLAGS.has(rest.slice(1));
  const equals = rest.indexOf("=");
  if (equals < 0) return false;
  return VALUE_FLAGS.has(rest.slice(0, equals)) && QUANTITY.test(rest.slice(equals + 1));
}

/** `rest` follows `-D`: a listed key with a value of the shape that key takes. */
function isAllowedProperty(rest: string): boolean {
  const equals = rest.indexOf("=");
  if (equals < 0) return false;
  const value = rest.slice(equals + 1);
  switch (rest.slice(0, equals)) {
    case "file.encoding":
    case "user.language":
    case "user.country":
      return isPlain(value, "._-", 32);
    case "pvpclient.shaderpack":
      return isPlain(value, SHADER_PACK_NAME_CHARS, MAX_SHADER_PACK_NAME);
    case "pvpclient.gputimers":
      return value === "true" || value === "false";
    default:
      return false;
  }
}

/** A non-empty run of ASCII letters and digits plus `extra`, at most `max` long. */
function isPlain(value: string, extra: string, max: number): boolean {
  return value.length > 0 && value.length <= max && [...value].every((char) => /[A-Za-z0-9]/.test(char) || extra.includes(char));
}
