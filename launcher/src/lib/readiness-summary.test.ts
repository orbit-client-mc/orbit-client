import { describe, expect, it } from "vitest";
import type { GameStatus, Readiness } from "./game-types";
import {
  formatBuiltAgo,
  gameNotice,
  jarFileName,
  latestLogPath,
  summarizeReadiness,
} from "./readiness-summary";

const NOW_SECONDS = 1_800_000_000;
const ready: Readiness = {
  target: "1.8.9-orbit",
  minecraft: null,
  javaMajor: 21,
  installed: null,
  java: { path: "C:/jdk/bin/java.exe", version: "21.0.2", major: 21, vendor: "Corretto" },
  jar: { path: "C:\\repo\\build\\libs\\pvpclient-0.1.0+mc1.8.9.jar", builtAt: NOW_SECONDS - 7200, newerSources: 0, newestSource: null },
  problems: [],
  instanceDir: "C:\\data\\instances\\default",
};
const idle: GameStatus = { state: "idle" };
const crashed: GameStatus = { state: "exited", code: 1, crashed: true, ranSeconds: 3 };

describe("summarizeReadiness", () => {
  it("describes a downloaded version by what is on disk, not by a local build", () => {
    const vanilla: Readiness = {
      ...ready,
      target: "26.3-vanilla",
      minecraft: "26.3",
      javaMajor: 25,
      installed: false,
      jar: null,
    };

    const missing = summarizeReadiness(vanilla, null, NOW_SECONDS);
    const present = summarizeReadiness({ ...vanilla, installed: true }, null, NOW_SECONDS);

    expect(missing).toMatchObject({ clientTerm: "Versión", client: "Minecraft 26.3", builtAgo: "Sin descargar", tone: "ok", label: "Listo para instalar" });
    expect(present).toMatchObject({ builtAgo: "Descargados", label: "Listo para jugar" });
  });

  it("describes the published 1.8.9 client like a download, with no build to compile", () => {
    const published: Readiness = { ...ready, minecraft: "1.8.9", installed: false, jar: null };

    const missing = summarizeReadiness(published, null, NOW_SECONDS);
    const present = summarizeReadiness({ ...published, installed: true }, null, NOW_SECONDS);
    const offline = summarizeReadiness(
      { ...published, problems: [{ kind: "clientUnavailable", message: "no release" }] },
      null,
      NOW_SECONDS,
    );

    expect(missing).toMatchObject({ client: "Minecraft 1.8.9", builtAgo: "Sin descargar", tone: "ok", label: "Listo para instalar" });
    expect(present).toMatchObject({ builtAgo: "Descargados", label: "Listo para jugar" });
    expect(offline).toMatchObject({ tone: "error", label: "No se pudo descargar el cliente Orbit." });
    expect(JSON.stringify([missing, present])).not.toMatch(/compil/i);
  });

  it("describes a modpack by the Minecraft it runs on", () => {
    const pack: Readiness = {
      ...ready,
      target: "pack:1KVo5zza",
      minecraft: "1.21.11",
      installed: true,
      jar: null,
    };

    const summary = summarizeReadiness(pack, null, NOW_SECONDS);

    expect(summary).toMatchObject({ clientTerm: "Versión", client: "Minecraft 1.21.11", builtAgo: "Descargados" });
  });

  it("says a modpack that is gone is not there, without talking about a local build", () => {
    const gone: Readiness = {
      ...ready,
      target: "pack:1KVo5zza",
      minecraft: null,
      javaMajor: 0,
      java: null,
      installed: null,
      jar: null,
      problems: [{ kind: "modpackUnavailable", problem: "missing" }],
    };

    const summary = summarizeReadiness(gone, null, NOW_SECONDS);

    expect(summary).toMatchObject({
      clientTerm: "Versión",
      client: "—",
      java: "—",
      builtAgo: null,
      tone: "error",
      label: "Modpack no disponible",
    });
  });

  it("says it is checking until the first answer", () => {
    const summary = summarizeReadiness(null, null, NOW_SECONDS);

    expect(summary.tone).toBe("checking");
    expect(summary.java).toBe("—");
  });

  it("describes the real Java runtime, never an assumed vendor", () => {
    const summary = summarizeReadiness(ready, null, NOW_SECONDS);

    expect(summary.java).toBe("21.0.2 (Corretto)");
  });

  it("shows just the version when the vendor is unknown", () => {
    const summary = summarizeReadiness({ ...ready, java: { ...ready.java!, vendor: null } }, null, NOW_SECONDS);

    expect(summary.java).toBe("21.0.2");
  });

  it("names the jar file and how long ago it was built", () => {
    const summary = summarizeReadiness(ready, null, NOW_SECONDS);

    expect(summary.client).toBe("pvpclient-0.1.0+mc1.8.9.jar");
    expect(summary.builtAgo).toBe("hace 2 horas");
    expect(summary.tone).toBe("ok");
    expect(summary.label).toBe("Listo para jugar");
  });

  it("warns, without blocking, when the jar is older than the code", () => {
    const stale: Readiness = { ...ready, jar: { ...ready.jar!, newerSources: 12, newestSource: "modules/pvp/src/A.java" } };

    const summary = summarizeReadiness(stale, null, NOW_SECONDS);

    expect(summary.tone).toBe("warning");
    expect(summary.label).toBe("Cliente desactualizado");
  });

  it("is an error that names the first problem when a launch would be refused", () => {
    const blocked: Readiness = { ...ready, java: null, problems: [{ kind: "javaNotFound", major: 21 }] };

    const summary = summarizeReadiness(blocked, null, NOW_SECONDS);

    expect(summary.tone).toBe("error");
    expect(summary.label).toContain("Java 21");
    expect(summary.java).toBe("No encontrado");
  });

  it("is an error when the backend cannot even report", () => {
    const summary = summarizeReadiness(null, { kind: "unknown", message: "x" }, NOW_SECONDS);

    expect(summary.tone).toBe("error");
  });

  it("shows a dash instead of a jar when there is none", () => {
    const summary = summarizeReadiness({ ...ready, jar: null, problems: [{ kind: "projectJarMissing", libsDir: "a" }] }, null, NOW_SECONDS);

    expect(summary.client).toBe("No compilado");
    expect(summary.builtAgo).toBeNull();
  });
});

describe("formatBuiltAgo", () => {
  it.each([
    [10, "hace un momento"],
    [90, "hace 1 minuto"],
    [3 * 3600, "hace 3 horas"],
    [26 * 3600, "hace 1 día"],
    [10 * 86400, "hace 10 días"],
  ])("after %i seconds reads %s", (seconds, expected) => {
    expect(formatBuiltAgo(NOW_SECONDS - seconds, NOW_SECONDS)).toBe(expected);
  });

  it("does not claim the future when the clocks disagree", () => {
    expect(formatBuiltAgo(NOW_SECONDS + 500, NOW_SECONDS)).toBe("hace un momento");
  });
});

describe("path helpers", () => {
  it("takes the jar file name from a Windows or a POSIX path", () => {
    expect(jarFileName("C:\\a\\b\\x.jar")).toBe("x.jar");
    expect(jarFileName("/a/b/x.jar")).toBe("x.jar");
  });

  it("builds the game's log file path with the separator the folder already uses", () => {
    expect(latestLogPath("C:\\data\\instances\\default")).toBe("C:\\data\\instances\\default\\logs\\latest.log");
    expect(latestLogPath("/home/a/instances/default")).toBe("/home/a/instances/default/logs/latest.log");
  });
});

describe("gameNotice", () => {
  const base = { readiness: ready, readinessError: null, launchError: null, status: idle, exitDismissed: false };

  it("has nothing to say when everything is in place", () => {
    expect(gameNotice(base)).toBeNull();
  });

  it("says the backend is unavailable when it could not report at all, keeping its text as detail", () => {
    const notice = gameNotice({ ...base, readiness: null, readinessError: { kind: "unknown", message: "no data dir" } });

    expect(notice).toMatchObject({ severity: "error", dismissible: false, detail: "no data dir" });
  });

  it("does not show an old reporting failure once a report arrived", () => {
    expect(gameNotice({ ...base, readinessError: { kind: "unknown", message: "late" } })).toBeNull();
  });

  it("shows why the launch was refused, with the next step, and lets it be closed", () => {
    const notice = gameNotice({ ...base, launchError: { kind: "javaNotFound", major: 21 } });

    expect(notice).toMatchObject({ severity: "error", dismissible: true });
    expect(notice?.message).toContain("Java 21");
    expect(notice?.next).toContain("PVPCLIENT_JAVA");
  });

  it("prefers the refusal over the readiness problems, which it usually repeats", () => {
    const notice = gameNotice({
      ...base,
      readiness: { ...ready, problems: [{ kind: "javaNotFound", major: 21 }] },
      launchError: { kind: "alreadyRunning" },
    });

    expect(notice?.message).toContain("ya se está iniciando");
  });

  it("shows the lasting problem instead of a refusal that only repeats it, so nothing closable comes straight back", () => {
    const blocked: Readiness = { ...ready, java: null, problems: [{ kind: "javaNotFound", major: 21 }] };

    const notice = gameNotice({ ...base, readiness: blocked, launchError: { kind: "javaNotFound", major: 21 } });

    expect(notice).toMatchObject({ severity: "error", dismissible: false });
    expect(notice?.message).toContain("Java 21");
  });

  it("offers to prepare isolation when only the administrator setup is missing", () => {
    const notice = gameNotice({ ...base, launchError: { kind: "isolation", step: "admin", message: "C:\\" } });

    expect(notice).toMatchObject({ severity: "error", dismissible: true, action: "prepareIsolation" });
  });

  it("offers no preparation for an isolation failure the administrator setup does not fix", () => {
    for (const step of ["parent folders", "was isolated", "start"]) {
      const notice = gameNotice({ ...base, launchError: { kind: "isolation", step, message: "m" } });

      expect(notice?.action, step).toBeUndefined();
    }
  });

  it("reports a crash, points at the logs and the log file, and can be closed", () => {
    const notice = gameNotice({ ...base, status: crashed });

    expect(notice).toMatchObject({ severity: "error", dismissible: true, action: "viewLogs" });
    expect(notice?.message).toContain("código 1");
    expect(notice?.detail).toContain("latest.log");
  });

  it("stays quiet about a crash the player already closed", () => {
    expect(gameNotice({ ...base, status: crashed, exitDismissed: true })).toBeNull();
  });

  it("stays quiet about a game that was closed normally", () => {
    expect(gameNotice({ ...base, status: { state: "exited", code: 0, crashed: false, ranSeconds: 900 } })).toBeNull();
  });

  it("lists the readiness problem when nothing else happened, and cannot be closed because it fixes itself", () => {
    const notice = gameNotice({ ...base, readiness: { ...ready, java: null, problems: [{ kind: "javaNotFound", major: 21 }, { kind: "projectJarMissing", libsDir: "a" }] } });

    expect(notice).toMatchObject({ severity: "error", dismissible: false });
    expect(notice?.message).toContain("Java 21");
    expect(notice?.more).toBe(1);
  });

  it("warns about a stale jar, naming the newest changed file, and does not block", () => {
    const stale: Readiness = { ...ready, jar: { ...ready.jar!, newerSources: 7, newestSource: "modules/visual/src/B.java" } };

    const notice = gameNotice({ ...base, readiness: stale });

    expect(notice).toMatchObject({ severity: "warning", dismissible: false });
    expect(notice?.message).toContain("7");
    expect(notice?.detail).toContain("modules/visual/src/B.java");
    expect(notice?.next).toContain("gradlew remapJar");
  });

  it("uses the singular for one changed file", () => {
    const stale: Readiness = { ...ready, jar: { ...ready.jar!, newerSources: 1, newestSource: "a" } };

    expect(gameNotice({ ...base, readiness: stale })?.message).toContain("1 archivo ");
  });

  it("says nothing about readiness while the game is starting or running", () => {
    const blocked: Readiness = { ...ready, java: null, problems: [{ kind: "javaNotFound", major: 21 }] };

    expect(gameNotice({ ...base, readiness: blocked, status: { state: "running", pid: 1, startedAt: 1 } })).toBeNull();
    expect(gameNotice({ ...base, readiness: blocked, status: { state: "starting" } })).toBeNull();
  });
});
