import { describe, expect, it } from "vitest";
import { describeExit, describeGameError, toGameError } from "./game-error";
import type { GameError, GameFailure, GameStatus } from "./game-types";

describe("toGameError", () => {
  it("keeps an error the backend produced", () => {
    const error: GameError = { kind: "javaNotFound", major: 21 };

    expect(toGameError(error)).toBe(error);
  });

  it("turns an IPC failure string into an unknown failure that keeps the text", () => {
    expect(toGameError("command game_launch not found")).toEqual({
      kind: "unknown",
      message: "command game_launch not found",
    });
  });

  it("turns an Error and anything else into an unknown failure", () => {
    expect(toGameError(new Error("boom"))).toEqual({ kind: "unknown", message: "boom" });
    expect(toGameError(undefined).kind).toBe("unknown");
    expect(toGameError({ kind: "somethingNew" }).kind).toBe("unknown");
  });
});

describe("describeGameError", () => {
  it("says what happened to a modpack that cannot be played, and what to do", () => {
    const problems = ["missing", "corrupt", "newerSchema", "unreadable"] as const;
    const views = problems.map((problem) => describeGameError({ kind: "modpackUnavailable", problem }));

    expect(new Set(views.map((view) => view.message)).size).toBe(problems.length);
    expect(views.every((view) => view.next !== undefined)).toBe(true);
    expect(toGameError({ kind: "modpackUnavailable", problem: "missing" }).kind).toBe("modpackUnavailable");
  });

  it("tells the player how to get Java 21", () => {
    const view = describeGameError({ kind: "javaNotFound", major: 21 });

    expect(view.message).toContain("Java 21");
    expect(view.next).toContain("PVPCLIENT_JAVA");
  });

  it("says to build the client when there is no jar, naming the folder searched", () => {
    const view = describeGameError({ kind: "projectJarMissing", libsDir: "C:/repo/build/libs" });

    expect(view.next).toContain("gradlew remapJar");
    expect(view.next).toContain("C:/repo/build/libs");
  });

  it("points a missing dependency list and missing game files at Gradle", () => {
    expect(describeGameError({ kind: "classpathListMissing", path: "C:/x.txt" }).next).toContain("gradlew remapJar");
    const files = describeGameError({ kind: "filesMissing", what: "the vanilla client", path: "C:/x.jar" });
    expect(files.next).toContain("gradlew runClient");
    expect(files.detail).toContain("C:/x.jar");
  });

  it("explains a rejected JVM argument with the same words as the Java editor", () => {
    const view = describeGameError({ kind: "invalidJvmArgs", arg: "-javaagent:evil.jar", code: "agent" });

    expect(view.message).toContain("-javaagent:evil.jar");
    expect(view.message).toContain("agente");
    expect(view.next).toContain("Java");
  });

  it("explains a rejected argument that has no single culprit", () => {
    const view = describeGameError({ kind: "invalidJvmArgs", arg: null, code: "tooLong" });

    expect(view.message).toContain("demasiado largo");
  });

  it("names the accepted memory range", () => {
    const view = describeGameError({ kind: "memoryOutOfRange", gb: 99 });

    expect(view.message).toContain("99");
    expect(view.message).toContain("1");
    expect(view.message).toContain("64");
  });

  it("reuses the account wording for a session failure and asks for the accounts to be re-read", () => {
    const view = describeGameError({ kind: "session", error: { kind: "signInRequired" } });

    expect(view.message).toContain("sesión");
    expect(view.refreshAccounts).toBe(true);
  });

  it("does not ask for the accounts to be re-read when the network failed", () => {
    const view = describeGameError({ kind: "session", error: { kind: "network" } });

    expect(view.message).toContain("conectar");
    expect(view.refreshAccounts).toBeFalsy();
  });

  it("keeps the technical text apart from the player-facing text", () => {
    const spawn = describeGameError({ kind: "spawn", message: "os error 5" });
    const instance = describeGameError({ kind: "instance", message: "disk full" });
    const unknown = describeGameError({ kind: "unknown", message: "weird" });

    expect(spawn.detail).toBe("os error 5");
    expect(instance.detail).toBe("disk full");
    expect(unknown.detail).toBe("weird");
    expect(spawn.message).not.toContain("os error");
  });

  it("covers every kind the backend can send", () => {
    const all: readonly GameFailure[] = [
      { kind: "javaNotFound", major: 21 },
      { kind: "projectJarMissing", libsDir: "a" },
      { kind: "clientUnavailable", message: "m" },
      { kind: "classpathListMissing", path: "a" },
      { kind: "filesMissing", what: "a", path: "b" },
      { kind: "invalidJvmArgs", arg: "-x", code: "notAnOption" },
      { kind: "memoryOutOfRange", gb: 0 },
      { kind: "invalidSession", field: "uuid" },
      { kind: "session", error: { kind: "noMinecraft" } },
      { kind: "alreadyRunning" },
      { kind: "instance", message: "m" },
      { kind: "spawn", message: "m" },
      { kind: "isolation", step: "admin", message: "C:\\" },
      { kind: "isolation", step: "start", message: "m" },
      { kind: "isolation", step: "was isolated", message: "m" },
      { kind: "unknown", message: "m" },
    ];

    for (const failure of all) {
      expect(describeGameError(failure).message.length, failure.kind).toBeGreaterThan(10);
    }
  });

  it("each isolation step points to a different way out, keeping the detail", () => {
    const steps = ["admin", "was isolated", "java"];

    const views = steps.map((step) => describeGameError({ kind: "isolation", step, message: `detail ${step}` }));

    expect(new Set(views.map((view) => view.message)).size).toBe(steps.length);
    views.forEach((view, index) => {
      expect(view.detail).toBe(`detail ${steps[index]}`);
      expect(view.next).toContain("Ajustes › Seguridad");
    });
  });
});

describe("describeExit", () => {
  const exited = (overrides: Partial<Extract<GameStatus, { state: "exited" }>>): GameStatus => ({
    state: "exited",
    code: 0,
    crashed: false,
    ranSeconds: 600,
    ...overrides,
  });

  it("says nothing about a game that was closed normally", () => {
    expect(describeExit(exited({}))).toBeNull();
    expect(describeExit({ state: "running", pid: 1, startedAt: 1 })).toBeNull();
    expect(describeExit({ state: "idle" })).toBeNull();
  });

  it("reports a crash with its exit code and how long it ran", () => {
    const view = describeExit(exited({ code: 1, crashed: true, ranSeconds: 95 }));

    expect(view?.message).toContain("código 1");
    expect(view?.message).toContain("1 min");
  });

  it("flags a game that died right after starting as a likely setup problem", () => {
    const view = describeExit(exited({ code: 1, crashed: true, ranSeconds: 3 }));

    expect(view?.message).toContain("3 s");
    expect(view?.next).toContain("Java");
  });

  it("copes with a process that has no exit code", () => {
    const view = describeExit(exited({ code: null, crashed: true, ranSeconds: 30 }));

    expect(view?.message).not.toContain("null");
  });
});
