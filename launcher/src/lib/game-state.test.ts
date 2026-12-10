import { describe, expect, it } from "vitest";
import {
  gamePhase,
  gameReducer,
  INITIAL_GAME_STATE,
  type GameState,
  MAX_LOG_LINES,
} from "./game-state";
import type { GameStatus, LogLine, Readiness } from "./game-types";

const line = (seq: number, text = `line ${seq}`): LogLine => ({ seq, level: "info", stream: "stdout", text });
const lines = (from: number, to: number): LogLine[] =>
  Array.from({ length: to - from + 1 }, (_, i) => line(from + i));
const running: GameStatus = { state: "running", pid: 10, startedAt: 1 };
const exited: GameStatus = { state: "exited", code: 0, crashed: false, ranSeconds: 60 };
const starting: GameStatus = { state: "starting" };

function apply(state: GameState, ...actions: Parameters<typeof gameReducer>[1][]): GameState {
  return actions.reduce(gameReducer, state);
}

describe("log lines", () => {
  it("appends the lines of each batch in order", () => {
    const state = apply(INITIAL_GAME_STATE, { type: "linesReceived", lines: lines(0, 2) }, { type: "linesReceived", lines: lines(3, 4) });

    expect(state.lines.map((l) => l.seq)).toEqual([0, 1, 2, 3, 4]);
  });

  it("drops a line it already has, so a snapshot and an event can overlap", () => {
    const state = apply(INITIAL_GAME_STATE, { type: "linesReceived", lines: lines(0, 4) }, { type: "linesReceived", lines: lines(3, 6) });

    expect(state.lines.map((l) => l.seq)).toEqual([0, 1, 2, 3, 4, 5, 6]);
  });

  it("keeps only the newest lines once the buffer is full, like the backend's", () => {
    const state = apply(INITIAL_GAME_STATE, { type: "linesReceived", lines: lines(0, MAX_LOG_LINES + 49) });

    expect(state.lines).toHaveLength(MAX_LOG_LINES);
    expect(state.lines[0].seq).toBe(50);
    expect(state.lines[state.lines.length - 1].seq).toBe(MAX_LOG_LINES + 49);
  });

  it("is a no-op for an empty batch", () => {
    const before = apply(INITIAL_GAME_STATE, { type: "linesReceived", lines: lines(0, 1) });

    expect(gameReducer(before, { type: "linesReceived", lines: [] })).toBe(before);
  });

  it("merges a snapshot taken after some live lines arrived, in order and without repeats", () => {
    const live = apply(INITIAL_GAME_STATE, { type: "linesReceived", lines: lines(8, 10) });

    const state = gameReducer(live, { type: "snapshotLoaded", epoch: live.epoch, status: running, lines: lines(0, 9) });

    expect(state.lines.map((l) => l.seq)).toEqual([0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10]);
    expect(state.status).toEqual(running);
  });

  it("adopts the status of a snapshot taken while no status event arrived", () => {
    const state = gameReducer(INITIAL_GAME_STATE, { type: "snapshotLoaded", epoch: INITIAL_GAME_STATE.epoch, status: running, lines: [] });

    expect(gamePhase(state)).toBe("running");
  });

  it("ignores a snapshot that a newer status event has overtaken, so it cannot bring back an older status", () => {
    const state = apply(
      INITIAL_GAME_STATE,
      { type: "statusChanged", status: starting },
      { type: "statusChanged", status: running },
      { type: "snapshotLoaded", epoch: 0, status: starting, lines: [] },
    );

    expect(state.status).toEqual(running);
  });
});

describe("a new launch", () => {
  it("clears the previous launch's lines when it starts", () => {
    const old = apply(INITIAL_GAME_STATE, { type: "statusChanged", status: exited }, { type: "linesReceived", lines: lines(0, 5) });

    const state = gameReducer(old, { type: "statusChanged", status: starting });

    expect(state.lines).toEqual([]);
    expect(state.status).toEqual(starting);
  });

  it("does not clear again for a second starting event of the same launch", () => {
    const state = apply(
      INITIAL_GAME_STATE,
      { type: "statusChanged", status: starting },
      { type: "linesReceived", lines: lines(0, 3) },
      { type: "statusChanged", status: starting },
    );

    expect(state.lines).toHaveLength(4);
  });

  it("starts counting line sequences afresh after the clear", () => {
    const state = apply(
      INITIAL_GAME_STATE,
      { type: "linesReceived", lines: lines(0, 5) },
      { type: "statusChanged", status: exited },
      { type: "statusChanged", status: starting },
      { type: "linesReceived", lines: lines(0, 1) },
    );

    expect(state.lines.map((l) => l.seq)).toEqual([0, 1]);
  });

  it("ignores a snapshot requested before the launch began, which would bring back the old lines", () => {
    const afterStart = apply(INITIAL_GAME_STATE, { type: "statusChanged", status: starting });

    const state = gameReducer(afterStart, { type: "snapshotLoaded", epoch: 0, status: exited, lines: lines(0, 9) });

    expect(state.lines).toEqual([]);
    expect(state.status).toEqual(starting);
  });

  it("keeps the old lines when the launch is refused before it starts, because no event clears them", () => {
    const state = apply(
      INITIAL_GAME_STATE,
      { type: "linesReceived", lines: lines(0, 2) },
      { type: "launchRequested" },
      { type: "launchRejected", error: { kind: "javaNotFound", major: 21 } },
    );

    expect(state.lines).toHaveLength(3);
  });
});

describe("requesting a launch", () => {
  it("is starting from the click, before any event arrives", () => {
    const state = gameReducer(INITIAL_GAME_STATE, { type: "launchRequested" });

    expect(gamePhase(state)).toBe("starting");
  });

  it("goes back to idle at once when the backend refuses, with the reason kept", () => {
    const state = apply(INITIAL_GAME_STATE, { type: "launchRequested" }, { type: "launchRejected", error: { kind: "javaNotFound", major: 21 } });

    expect(gamePhase(state)).toBe("idle");
    expect(state.launchError).toEqual({ kind: "javaNotFound", major: 21 });
  });

  it("forgets the last refusal and crash notice when a new launch is requested", () => {
    const failed = apply(INITIAL_GAME_STATE, { type: "launchRequested" }, { type: "launchRejected", error: { kind: "javaNotFound", major: 21 } });

    const state = gameReducer(failed, { type: "launchRequested" });

    expect(state.launchError).toBeNull();
  });

  it("stops requesting once the backend accepted the launch", () => {
    const state = apply(INITIAL_GAME_STATE, { type: "launchRequested" }, { type: "launchAccepted" });

    expect(state.requesting).toBe(false);
  });

  it("closes the error notice when the player dismisses it", () => {
    const state = apply(
      INITIAL_GAME_STATE,
      { type: "launchRequested" },
      { type: "launchRejected", error: { kind: "javaNotFound", major: 21 } },
      { type: "noticeDismissed" },
    );

    expect(state.launchError).toBeNull();
  });

  it("drops a refusal about isolation once the isolation setting changes", () => {
    const state = apply(
      INITIAL_GAME_STATE,
      { type: "launchRequested" },
      { type: "launchRejected", error: { kind: "isolation", step: "admin", message: "m" } },
      { type: "isolationChanged" },
    );

    expect(state.launchError).toBeNull();
  });

  it("keeps any other notice when the isolation setting changes", () => {
    const refused = apply(
      INITIAL_GAME_STATE,
      { type: "launchRequested" },
      { type: "launchRejected", error: { kind: "javaNotFound", major: 21 } },
    );

    const state = gameReducer(refused, { type: "isolationChanged" });

    expect(state).toBe(refused);
    expect(state.exitDismissed).toBe(false);
  });

  it("shows a crash notice again for the next crash even if the last one was dismissed", () => {
    const crashed: GameStatus = { state: "exited", code: 1, crashed: true, ranSeconds: 5 };
    const dismissed = apply(
      INITIAL_GAME_STATE,
      { type: "statusChanged", status: crashed },
      { type: "noticeDismissed" },
    );
    expect(dismissed.exitDismissed).toBe(true);

    const next = apply(dismissed, { type: "statusChanged", status: starting }, { type: "statusChanged", status: crashed });

    expect(next.exitDismissed).toBe(false);
  });
});

describe("phase", () => {
  it.each([
    [{ state: "idle" }, "idle"],
    [{ state: "starting" }, "starting"],
    [running, "running"],
    [exited, "idle"],
  ] as const)("is derived from the status %j", (status, phase) => {
    expect(gamePhase({ ...INITIAL_GAME_STATE, status })).toBe(phase);
  });

  it("stays running even while a launch request is pending", () => {
    expect(gamePhase({ ...INITIAL_GAME_STATE, status: running, requesting: true })).toBe("running");
  });
});

describe("readiness", () => {
  const readiness: Readiness = { target: "1.8.9-orbit", minecraft: null, javaMajor: 21, installed: null, java: null, jar: null, problems: [], instanceDir: "C:/i" };

  it("keeps the latest result and clears an earlier failure", () => {
    const failed = gameReducer(INITIAL_GAME_STATE, { type: "readinessFailed", error: { kind: "unknown", message: "x" } });

    const state = gameReducer(failed, { type: "readinessLoaded", readiness });

    expect(state.readiness).toBe(readiness);
    expect(state.readinessError).toBeNull();
  });
});
