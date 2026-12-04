import type { GamePhase } from "./game-state";

/** What may change in an instance's mods while a game is open. The backend enforces the same. */
export interface ModLock {
  /** Adding only brings new files, so the open game is not touched. */
  readonly canInstall: boolean;
  /** Disabling and removing change files the open game is using. */
  readonly canEdit: boolean;
  /** Why something is off, or when what is added takes effect. */
  readonly note: string | null;
}

const FREE: ModLock = { canInstall: true, canEdit: true, note: null };

/** `isInUse`: the instance whose mods these are is the one being played. */
export function modLock(phase: GamePhase, isInUse: boolean): ModLock {
  if (phase === "starting") {
    return {
      canInstall: false,
      canEdit: false,
      note: "Se está abriendo el juego: podrás cambiar mods cuando haya arrancado.",
    };
  }
  if (phase === "idle" || !isInUse) return FREE;
  return {
    canInstall: true,
    canEdit: false,
    note: "Este juego está abierto: lo que instales se cargará la próxima vez que lo abras. Para desactivar o quitar, ciérralo.",
  };
}
