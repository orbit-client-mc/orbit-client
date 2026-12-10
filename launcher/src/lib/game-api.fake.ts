import type { GameApi } from "./game-api";
import type { GameError, GameStatus, InstallProgress, LogLevel, LogLine, Readiness } from "./game-types";
import { packIdOf, type PlayTarget, type FixedTarget, fixedChoice } from "./targets";

/**
 * DEV ONLY: a scripted stand-in for the Rust backend, so the Play flow can be driven in a browser.
 * `?game=` picks the scenario:
 *   ok (default)   starts, runs until stopped
 *   running        the game is already running when the page loads (a reload mid-game)
 *   crash          starts, then dies with an error a few seconds later
 *   flood          starts and keeps printing a line every 60 ms (to watch the log follow the output)
 *   stale          the jar is older than the sources (a warning, not a blocker)
 *   nojava | nojar the launch is refused for lack of Java 21 / of a built client
 *   noisolation    isolation is saved on but this PC is not prepared for it
 *   badargs        the launch is refused because of a forbidden JVM argument
 *   signin         the launch is refused because the saved login was revoked
 *   nospace        installing 26.3 is refused for lack of disk space
 *
 * With any 26.3 mode chosen, the first launch "downloads" it, so progress and Cancel can be tried.
 */

const INSTANCE_DIR = "C:\\Users\\jugador\\AppData\\Roaming\\PvPClient\\instances\\default";
const JAR_PATH = "C:\\Users\\jugador\\IdeaProjects\\PvPClient\\build\\libs\\pvpclient-0.1.0+mc1.8.9.jar";
const JAVA_PATH = "C:\\Users\\jugador\\.jdks\\corretto-21.0.2\\bin\\java.exe";
const SECONDS_PER_HOUR = 3600;
const STEP_MS = 280;
const STARTING_MS = 900;
const CRASH_AFTER_MS = 2400;
const FLOOD_MS = 60;
const DOWNLOAD_STEPS = 12;
const DOWNLOAD_STEP_MS = 400;
const DOWNLOAD_BYTES = 555 * 1024 * 1024;

const STARTUP: readonly string[] = [
  "[04:37:12] [main/INFO] (FabricLoader) Loading Minecraft 1.8.9 with Fabric Loader 0.20.1",
  "[04:37:12] [main/INFO] (FabricLoader) Loading 74 mods:",
  "\t- fabricloader 0.20.1",
  "\t- pvpclient 0.1.0+mc1.8.9",
  "[04:37:12] [main/WARN] (FabricLoader) Found 1 non-fabric mod:",
  "\t- conditional-mixin-1.0.0.jar",
  "[04:37:14] [main/ERROR] (FabricLoader/Mixin) Failed reading REFMAP JSON from : java.lang.NullPointerException",
  "\tat org.spongepowered.asm.mixin.refmap.ReferenceMapper.setResourceName(ReferenceMapper.java:42)",
  "[04:37:14] [main/WARN] (FabricLoader/Mixin) Reference map '' for mixins.celeritas.json could not be read.",
  "[04:37:18] [Client thread/INFO] (Minecraft) Setting user: Jugador",
  "[04:37:19] [Client thread/INFO] (Minecraft) LWJGL Version: 3.3.3",
  "[04:37:20] [Client thread/INFO] (Minecraft) Created: 512x512 textures-atlas",
  "[04:37:21] [Client thread/INFO] (PvPClient) PvPClient started on 1.8.9",
];

const CRASH_LINES: readonly string[] = [
  "[04:37:21] [Client thread/ERROR] (Minecraft) Unable to launch",
  "java.lang.IllegalStateException: Failed to initialize the renderer",
  "\tat net.minecraft.client.Minecraft.init(Minecraft.java:530)",
];

export function createFakeGameApi(params: URLSearchParams): GameApi {
  const scenario = params.get("game") ?? "ok";
  const statusHandlers = new Set<(status: GameStatus) => void>();
  const logHandlers = new Set<(lines: readonly LogLine[]) => void>();
  const progressHandlers = new Set<(progress: InstallProgress) => void>();
  let isDownloaded = false;
  let cancelDownload: (() => void) | null = null;
  let timers: ReturnType<typeof setTimeout>[] = [];
  let startedAt = 0;
  let status: GameStatus = scenario === "running" ? { state: "running", pid: 4242, startedAt: nowSeconds() - 95 } : { state: "idle" };
  let lines: LogLine[] = scenario === "running" ? STARTUP.map((text, seq) => toLine(seq, text)) : [];

  const later = (ms: number, action: () => void) => timers.push(setTimeout(action, ms));
  const setStatus = (next: GameStatus) => {
    status = next;
    statusHandlers.forEach((handler) => handler(next));
  };
  const emit = (texts: readonly string[]) => {
    const batch = texts.map((text, i) => toLine(lines.length + i, text));
    lines = [...lines, ...batch];
    logHandlers.forEach((handler) => handler(batch));
  };
  const clearTimers = () => {
    timers.forEach(clearTimeout);
    timers = [];
  };

  function refusal(): GameError | null {
    switch (scenario) {
      case "nojava":
        return { kind: "javaNotFound", major: 21 };
      case "nojar":
        return { kind: "projectJarMissing", libsDir: "C:\\Users\\jugador\\IdeaProjects\\PvPClient\\build\\libs" };
      case "noisolation":
        return { kind: "isolation", step: "admin", message: "cannot open C:\\, C:\\Users to the game" };
      case "badargs":
        return { kind: "invalidJvmArgs", arg: "-javaagent:evil.jar", code: "agent" };
      case "signin":
        return { kind: "session", error: { kind: "signInRequired" } };
      default:
        return null;
    }
  }

  function begin() {
    lines = [];
    startedAt = nowSeconds();
    setStatus({ state: "starting" });
    STARTUP.forEach((text, i) => later(STARTING_MS + i * STEP_MS, () => emit([text])));
    const runningAt = STARTING_MS + STARTUP.length * STEP_MS;
    later(runningAt, () => setStatus({ state: "running", pid: 4242, startedAt }));
    if (scenario === "flood") flood(runningAt, 0);
    if (scenario === "crash") {
      later(runningAt + CRASH_AFTER_MS, () => {
        emit(CRASH_LINES);
        setStatus({ state: "exited", code: 1, crashed: true, ranSeconds: nowSeconds() - startedAt });
      });
    }
  }

  /** Reports a download a step at a time; rejects, like the backend, when it is cancelled. */
  function download(): Promise<void> {
    setStatus({ state: "starting" });
    return new Promise((resolve, reject) => {
      cancelDownload = () => {
        cancelDownload = null;
        clearTimers();
        setStatus({ state: "idle" });
        reject({ kind: "installCancelled" } satisfies GameError);
      };
      for (let step = 0; step <= DOWNLOAD_STEPS; step++) {
        later(step * DOWNLOAD_STEP_MS, () => {
          const progress = { doneBytes: (DOWNLOAD_BYTES * step) / DOWNLOAD_STEPS, totalBytes: DOWNLOAD_BYTES };
          progressHandlers.forEach((handler) => handler(progress));
          if (step < DOWNLOAD_STEPS) return;
          cancelDownload = null;
          isDownloaded = true;
          resolve();
        });
      }
    });
  }

  /** One line every `FLOOD_MS` until the game is stopped, to watch the log follow the output. */
  function flood(after: number, count: number) {
    later(after + FLOOD_MS, () => {
      emit([`[04:38:00] [Client thread/INFO] (Minecraft) tick ${count}`]);
      flood(0, count + 1);
    });
  }

  return {
    readiness: async (target) => readinessFor(scenario, target, isDownloaded),
    status: async () => status,
    logs: async () => lines,
    launch: async (_uuid, target) => {
      if (status.state === "starting" || status.state === "running") throw { kind: "alreadyRunning" } satisfies GameError;
      const error = refusal();
      if (error !== null) throw error;
      if (target !== "1.8.9-orbit" && !isDownloaded) {
        if (scenario === "nospace") throw { kind: "diskSpace", neededMb: 1067, freeMb: 480 } satisfies GameError;
        await download();
      }
      begin();
    },
    stop: async () => {
      if (cancelDownload !== null) {
        cancelDownload();
        return true;
      }
      if (status.state !== "running") return false;
      clearTimers();
      setStatus({ state: "exited", code: null, crashed: false, ranSeconds: nowSeconds() - startedAt });
      return true;
    },
    onStatus: async (handler) => {
      statusHandlers.add(handler);
      return () => statusHandlers.delete(handler);
    },
    onLogs: async (handler) => {
      logHandlers.add(handler);
      return () => logHandlers.delete(handler);
    },
    onProgress: async (handler) => {
      progressHandlers.add(handler);
      return () => progressHandlers.delete(handler);
    },
  };
}

/** Close enough to the backend's table for the screens. */
function fakeJavaFor(minecraft: string): number {
  if (minecraft.startsWith("26.")) return 25;
  const minor = Number(minecraft.split(".")[1]);
  if (minor <= 16) return 8;
  return minor <= 20 ? 17 : 21;
}

function readinessFor(scenario: string, target: PlayTarget, isDownloaded: boolean): Readiness {
  if (target !== "1.8.9-orbit") {
    const pack = packIdOf(target);
    const minecraft = pack === null ? fixedChoice(target as FixedTarget).version : "1.21.11";
    const major = fakeJavaFor(minecraft);
    return {
      target,
      minecraft,
      javaMajor: major,
      installed: isDownloaded,
      java:
        scenario === "nojava"
          ? null
          : { path: JAVA_PATH, version: `${major}.0.1`, major, vendor: "Corretto" },
      jar: null,
      problems: scenario === "nojava" ? [{ kind: "javaNotFound", major }] : [],
      instanceDir: INSTANCE_DIR.replace("default", pack === null ? target : `pack-${pack}`),
    };
  }
  const builtAt = nowSeconds() - 2 * SECONDS_PER_HOUR;
  const stale = scenario === "stale";
  return {
    target,
    minecraft: null,
    javaMajor: 21,
    installed: null,
    java: scenario === "nojava" ? null : { path: JAVA_PATH, version: "21.0.2", major: 21, vendor: "Corretto" },
    jar:
      scenario === "nojar"
        ? null
        : {
            path: JAR_PATH,
            builtAt,
            newerSources: stale ? 359 : 0,
            newestSource: stale ? "modules/visual/src/main/java/me/hazch/pvpclient/visual/PackHost.java" : null,
          },
    problems: problemsFor(scenario),
    instanceDir: INSTANCE_DIR,
  };
}

function problemsFor(scenario: string): readonly GameError[] {
  if (scenario === "nojava") return [{ kind: "javaNotFound", major: 21 }];
  if (scenario === "nojar") return [{ kind: "projectJarMissing", libsDir: "C:\\Users\\jugador\\IdeaProjects\\PvPClient\\build\\libs" }];
  return [];
}

function toLine(seq: number, text: string): LogLine {
  return { seq, level: levelOf(text), stream: "stdout", text };
}

/** Continuation lines (a stack trace, the mod list) take the level of the line above, as the backend does. */
let lastLevel: LogLevel = "info";
function levelOf(text: string): LogLevel {
  const match = /^\[\d\d:\d\d:\d\d\] \[[^\]]*\/(INFO|WARN|ERROR|DEBUG)\]/.exec(text);
  if (match !== null) lastLevel = match[1].toLowerCase() as LogLevel;
  return lastLevel;
}

function nowSeconds(): number {
  return Math.floor(Date.now() / 1000);
}
