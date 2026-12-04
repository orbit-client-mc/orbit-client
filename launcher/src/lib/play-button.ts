import { describeAuthError } from "./auth-error";
import type { PlayGate } from "./auth-state";
import type { GamePhase } from "./game-state";
import type { InstallProgress } from "./game-types";

export interface PlayButtonView {
  readonly label: string;
  readonly disabled: boolean;
  /** What pressing it does. */
  readonly action: "play" | "stop" | "signIn" | "none";
  /** One line beside the button saying why it reads or acts as it does. */
  readonly hint?: string;
}

/** What the files of the chosen version look like right now. */
export interface DownloadView {
  /** The version has to be downloaded before it can start. */
  readonly needsInstall: boolean;
  readonly progress: InstallProgress | null;
}

const NOTHING_TO_DOWNLOAD: DownloadView = { needsInstall: false, progress: null };
const BYTES_PER_MB = 1024 * 1024;

/**
 * A game that is running takes over the button whatever the account says: the player must always be
 * able to stop it, and a login that expired meanwhile only matters for the next launch.
 */
export function playButtonView(
  gate: PlayGate,
  phase: GamePhase,
  { needsInstall, progress }: DownloadView = NOTHING_TO_DOWNLOAD,
): PlayButtonView {
  if (phase === "running") return { label: "DETENER", disabled: false, action: "stop", hint: "El juego está en marcha." };
  if (phase === "starting") {
    if (progress !== null && progress.doneBytes < progress.totalBytes) {
      return { label: "CANCELAR", disabled: false, action: "stop", hint: describeProgress(progress) };
    }
    return { label: "INICIANDO…", disabled: true, action: "none" };
  }
  switch (gate.kind) {
    case "loading":
      return { label: "JUGAR", disabled: true, action: "none" };
    case "unavailable":
      return { label: "JUGAR", disabled: true, action: "none", hint: describeAuthError(gate.error).message };
    case "needsAccount":
      return {
        label: "INICIAR SESIÓN",
        disabled: false,
        action: "signIn",
        hint: "Necesitas una cuenta de Microsoft con Minecraft.",
      };
    case "needsSignIn":
      return {
        label: "INICIAR SESIÓN",
        disabled: false,
        action: "signIn",
        hint: `La sesión de ${gate.account.username} caducó.`,
      };
    case "ready":
      return needsInstall
        ? { label: "INSTALAR Y JUGAR", disabled: false, action: "play", hint: "Primero se descarga la versión." }
        : { label: "JUGAR", disabled: false, action: "play" };
  }
}

/** "Descargando 120 de 555 MB (21 %)". */
export function describeProgress({ doneBytes, totalBytes }: InstallProgress): string {
  const megabytes = (bytes: number) => Math.round(bytes / BYTES_PER_MB);
  const percent = totalBytes === 0 ? 0 : Math.floor((doneBytes / totalBytes) * 100);
  return `Descargando ${megabytes(doneBytes)} de ${megabytes(totalBytes)} MB (${percent} %)`;
}
