import { useCallback, useEffect, useReducer, useRef } from "react";
import type { GameApi } from "@/lib/game-api";
import { toGameError } from "@/lib/game-error";
import { type GamePhase, type GameState, gamePhase, gameReducer, INITIAL_GAME_STATE } from "@/lib/game-state";
import type { GameFailure } from "@/lib/game-types";
import type { PlayTarget } from "@/lib/targets";
import type { JvmSettings } from "@/lib/types";

/** How often a snapshot is asked for again when a status event overtook it. */
const SNAPSHOT_ATTEMPTS = 3;

export interface GameController {
  readonly state: GameState;
  readonly phase: GamePhase;
  /** Resolves to why the launch was refused, or `null` when the game started. */
  launch(uuid: string, jvm: JvmSettings): Promise<GameFailure | null>;
  /** Cancels a download or stops the game. */
  stop(): void;
  dismissNotice(): void;
  /** The player prepared isolation or switched it on or off. */
  isolationChanged(): void;
}

/**
 * The game: its status, its output and whether a launch would work. The backend owns all of it, so
 * the window listens first, then asks for what it missed, and merges by line number. `target` is what
 * Play would start.
 */
export function useGame(api: GameApi, target: PlayTarget): GameController {
  const [state, dispatch] = useReducer(gameReducer, INITIAL_GAME_STATE);
  // Counts the status events received, in step with the reducer's `epoch`: it is bumped in the same
  // synchronous step as the dispatch, and the reducer handles actions in the order they were sent.
  const statusEvents = useRef(0);
  const readinessRequest = useRef(0);

  const refreshReadiness = useCallback(() => {
    const request = ++readinessRequest.current;
    api.readiness(target).then(
      (readiness) => {
        if (request === readinessRequest.current) dispatch({ type: "readinessLoaded", readiness });
      },
      (error: unknown) => {
        if (request === readinessRequest.current) dispatch({ type: "readinessFailed", error: toGameError(error) });
      },
    );
  }, [api, target]);

  useEffect(() => {
    let active = true;
    const stops: Array<() => void> = [];
    const listen = async () => {
      const [stopStatus, stopLogs, stopProgress] = await Promise.all([
        api.onStatus((status) => {
          if (!active) return;
          statusEvents.current += 1;
          dispatch({ type: "statusChanged", status });
        }),
        api.onLogs((lines) => {
          if (active) dispatch({ type: "linesReceived", lines });
        }),
        api.onProgress((progress) => {
          if (active) dispatch({ type: "progressReported", progress });
        }),
      ]);
      stops.push(stopStatus, stopLogs, stopProgress);
      if (!active) {
        stops.forEach((stop) => stop());
        return;
      }
      await loadSnapshot();
    };
    // A status event can arrive between asking and getting the answer; the reducer then drops the
    // answer as older than what the window knows, and it is asked for again.
    const loadSnapshot = async () => {
      for (let attempt = 0; attempt < SNAPSHOT_ATTEMPTS && active; attempt++) {
        const asked = statusEvents.current;
        const [status, lines] = await Promise.all([api.status(), api.logs()]);
        if (!active) return;
        dispatch({ type: "snapshotLoaded", epoch: asked, status, lines });
        if (statusEvents.current === asked) return;
      }
    };
    listen().catch((error: unknown) => {
      if (active) dispatch({ type: "readinessFailed", error: toGameError(error) });
    });
    return () => {
      active = false;
      stops.forEach((stop) => stop());
    };
  }, [api]);

  // The build can change while the launcher stays open (a `gradlew remapJar` in another window), so
  // the check is repeated when a game ends and when the window regains focus.
  const statusKind = state.status.state;
  useEffect(() => {
    if (statusKind === "starting") return;
    refreshReadiness();
  }, [statusKind, refreshReadiness]);

  useEffect(() => {
    window.addEventListener("focus", refreshReadiness);
    return () => window.removeEventListener("focus", refreshReadiness);
  }, [refreshReadiness]);

  const launch = useCallback(
    async (uuid: string, jvm: JvmSettings): Promise<GameFailure | null> => {
      dispatch({ type: "launchRequested" });
      try {
        await api.launch(uuid, target, jvm);
        dispatch({ type: "launchAccepted" });
        return null;
      } catch (raw) {
        // A refusal sends no status event (nothing started), so the window clears its own flag.
        const error = toGameError(raw);
        dispatch({ type: "launchRejected", error });
        // A failed or cancelled download can still have changed what is on disk.
        refreshReadiness();
        return error;
      }
    },
    [api, target, refreshReadiness],
  );

  const stop = useCallback(() => {
    // Stopping a game that already ended is not an error (the backend answers `false`). If the
    // backend itself is unavailable the readiness notice already says so, with the cause.
    api.stop().catch(() => undefined);
  }, [api]);

  const dismissNotice = useCallback(() => dispatch({ type: "noticeDismissed" }), []);
  const isolationChanged = useCallback(() => dispatch({ type: "isolationChanged" }), []);

  // The answer about the previous choice says nothing about this one.
  const current = state.readiness?.target === target ? state : { ...state, readiness: null };

  return { state: current, phase: gamePhase(state), launch, stop, dismissNotice, isolationChanged };
}
