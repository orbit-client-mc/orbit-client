import type { GameFailure, GameStatus, InstallProgress, LogLine, Readiness } from "./game-types";

/** The backend keeps this many lines per launch; the window keeps the same, so a long session cannot grow it. */
export const MAX_LOG_LINES = 5000;

export type GamePhase = "idle" | "starting" | "running";

export interface GameState {
  readonly status: GameStatus;
  readonly lines: readonly LogLine[];
  /**
   * Counts status events. A snapshot asked for before one arrived is older than what the window
   * already knows, so it is dropped (and asked for again) instead of rolling the status back.
   */
  readonly epoch: number;
  /** Play was pressed and the backend has not answered yet. */
  readonly requesting: boolean;
  /** Why the backend refused the last launch. Refusals come with no status event. */
  readonly launchError: GameFailure | null;
  /** The player closed the notice about how the last launch ended. */
  readonly exitDismissed: boolean;
  readonly readiness: Readiness | null;
  readonly readinessError: GameFailure | null;
  /** The download under way before a launch; `null` when there is none. */
  readonly progress: InstallProgress | null;
}

export type GameAction =
  | { readonly type: "statusChanged"; readonly status: GameStatus }
  | { readonly type: "linesReceived"; readonly lines: readonly LogLine[] }
  | { readonly type: "snapshotLoaded"; readonly epoch: number; readonly status: GameStatus; readonly lines: readonly LogLine[] }
  | { readonly type: "launchRequested" }
  | { readonly type: "launchAccepted" }
  | { readonly type: "launchRejected"; readonly error: GameFailure }
  | { readonly type: "noticeDismissed" }
  | { readonly type: "isolationChanged" }
  | { readonly type: "progressReported"; readonly progress: InstallProgress }
  | { readonly type: "readinessLoaded"; readonly readiness: Readiness }
  | { readonly type: "readinessFailed"; readonly error: GameFailure };

export const INITIAL_GAME_STATE: GameState = {
  status: { state: "idle" },
  lines: [],
  epoch: 0,
  requesting: false,
  launchError: null,
  exitDismissed: false,
  readiness: null,
  readinessError: null,
  progress: null,
};

export function gameReducer(state: GameState, action: GameAction): GameState {
  switch (action.type) {
    case "statusChanged":
      return withStatus(state, action.status);
    case "linesReceived": {
      const lines = mergeLines(state.lines, action.lines);
      return lines === state.lines ? state : { ...state, lines };
    }
    case "snapshotLoaded":
      if (action.epoch !== state.epoch) return state;
      return { ...state, status: action.status, lines: mergeLines(state.lines, action.lines) };
    case "launchRequested":
      return { ...state, requesting: true, launchError: null, progress: null };
    case "launchAccepted":
      return { ...state, requesting: false, progress: null };
    case "launchRejected": {
      // Cancelling is what the player asked for: there is nothing to tell them.
      const launchError = action.error.kind === "installCancelled" ? null : action.error;
      return { ...state, requesting: false, launchError, progress: null };
    }
    case "progressReported":
      // A report that arrives after the launch ended must not bring the download back.
      return gamePhase(state) === "starting" ? { ...state, progress: action.progress } : state;
    case "noticeDismissed":
      return { ...state, launchError: null, exitDismissed: true };
    case "isolationChanged":
      // A refusal about it no longer holds, and its button would turn the setting back on.
      return state.launchError?.kind === "isolation" ? { ...state, launchError: null } : state;
    case "readinessLoaded":
      return { ...state, readiness: action.readiness, readinessError: null };
    case "readinessFailed":
      return { ...state, readinessError: action.error };
  }
}

/** What the Play button has to say: the game's own status, or "starting" between the click and the first event. */
export function gamePhase(state: Pick<GameState, "status" | "requesting">): GamePhase {
  if (state.status.state === "running") return "running";
  if (state.status.state === "starting" || state.requesting) return "starting";
  return "idle";
}

function withStatus(state: GameState, status: GameStatus): GameState {
  const progress = status.state === "starting" ? state.progress : null;
  const base = { ...state, status, progress, epoch: state.epoch + 1 };
  // The previous launch's lines go when a launch begins. A repeated `starting` (the same launch seen
  // twice) must not clear the lines that arrived in between.
  if (status.state === "starting" && state.status.state !== "starting") {
    return { ...base, lines: [], exitDismissed: false };
  }
  return base;
}

/** Both lists are in `seq` order. The result is too, has no repeats and is capped at `MAX_LOG_LINES`. */
function mergeLines(existing: readonly LogLine[], incoming: readonly LogLine[]): readonly LogLine[] {
  if (incoming.length === 0) return existing;
  const last = existing[existing.length - 1];
  const appended =
    last === undefined || incoming[0].seq > last.seq ? [...existing, ...incoming] : union(existing, incoming);
  return appended.length > MAX_LOG_LINES ? appended.slice(appended.length - MAX_LOG_LINES) : appended;
}

function union(existing: readonly LogLine[], incoming: readonly LogLine[]): readonly LogLine[] {
  const bySeq = new Map<number, LogLine>();
  for (const line of existing) bySeq.set(line.seq, line);
  for (const line of incoming) if (!bySeq.has(line.seq)) bySeq.set(line.seq, line);
  return [...bySeq.values()].sort((a, b) => a.seq - b.seq);
}
