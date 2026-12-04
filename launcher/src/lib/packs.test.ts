import { describe, expect, it } from "vitest";
import {
  describeInstalled,
  describePackError,
  describePackProblem,
  describePackProgress,
  packName,
  type PackError,
  type PackSummary,
  playablePacks,
} from "./packs";

const pack: PackSummary = {
  id: "1KVo5zza",
  name: "Fabulously Optimized",
  versionNumber: "12.3.0",
  minecraft: "1.21.11",
  iconUrl: null,
  problem: null,
};
const damaged: PackSummary = { id: "AbC", name: null, versionNumber: null, minecraft: null, iconUrl: null, problem: "corrupt" };
const MB = 1024 * 1024;

describe("packs", () => {
  it("names a damaged pack by its id, so it can still be told apart and removed", () => {
    expect(packName(pack)).toBe("Fabulously Optimized");
    expect(packName(damaged)).toBe("Modpack dañado (AbC)");
  });

  it("offers to play only the packs that have no problem", () => {
    expect(playablePacks([damaged, pack])).toEqual([pack]);
  });

  it("says why a pack cannot be played", () => {
    const problems = ["missing", "corrupt", "newerSchema", "unreadable"] as const;

    const texts = problems.map(describePackProblem);

    expect(new Set(texts).size).toBe(problems.length);
    expect(describePackProblem("newerSchema")).toContain("launcher más nuevo");
  });
});

describe("describePackProgress", () => {
  it("names the stage and how far it is", () => {
    expect(describePackProgress(null)).toBe("Preparando…");
    expect(describePackProgress({ stage: "pack", doneBytes: MB, totalBytes: 4 * MB })).toBe(
      "Descargando el modpack… 1 de 4 MB",
    );
    expect(describePackProgress({ stage: "files", doneBytes: 120 * MB, totalBytes: 555 * MB })).toBe(
      "Descargando archivos… 120 de 555 MB",
    );
    expect(describePackProgress({ stage: "extracting", doneBytes: 0, totalBytes: 0 })).toBe("Extrayendo…");
  });
});

describe("describeInstalled", () => {
  it("mentions what was left out only when something was", () => {
    expect(describeInstalled({ pack, skippedFiles: 0 })).toBe("Instalado Fabulously Optimized.");
    expect(describeInstalled({ pack, skippedFiles: 1 })).toContain("Se omitió 1 archivo");
    expect(describeInstalled({ pack, skippedFiles: 3 })).toContain("Se omitieron 3 archivos");
  });
});

describe("describePackError", () => {
  const errors: readonly PackError[] = [
    { kind: "busy" },
    { kind: "alreadyInstalled" },
    { kind: "folderInTheWay", folder: "C:\\i\\pack-X" },
    { kind: "notInstalled" },
    { kind: "gameRunning" },
    { kind: "leftInKept", keptDir: "C:\\kept\\Pack 2026-11-28" },
    { kind: "linkedIntoPack", path: "C:\\i\\saves\\Linked" },
    { kind: "newerLauncher" },
    { kind: "removeDenied", message: "m" },
    { kind: "unsupportedMinecraft", minecraft: "1.20.1" },
    { kind: "noCompatibleVersion" },
    { kind: "javaNotFound", major: 25 },
    { kind: "cancelled" },
    { kind: "invalidPack", message: "unsafe path" },
    { kind: "tooLarge" },
    { kind: "invalidResponse", message: "m" },
    { kind: "network", url: "u", message: "m" },
    { kind: "integrity", file: "f.jar" },
    { kind: "diskSpace", neededMb: 900, freeMb: 100 },
    { kind: "publishDenied", message: "m" },
    { kind: "storage", message: "m" },
  ];

  it("has its own words for every kind the backend sends", () => {
    const texts = errors.map(describePackError);

    expect(new Set(texts).size).toBe(errors.length);
    expect(texts).not.toContain(describePackError("boom"));
  });

  it("carries the details the player needs", () => {
    expect(describePackError({ kind: "folderInTheWay", folder: "C:\\i\\pack-X" })).toContain("C:\\i\\pack-X");
    expect(describePackError({ kind: "javaNotFound", major: 25 })).toContain("Java 25");
    expect(describePackError({ kind: "diskSpace", neededMb: 900, freeMb: 100 })).toContain("900 MB");
    expect(describePackError({ kind: "gameRunning" })).toContain("Cierra el juego o espera");
    expect(describePackError({ kind: "removeDenied", message: "m" })).toContain("No se ha borrado nada");
    // Whoever is told the removal failed must also be told where their worlds are.
    expect(describePackError({ kind: "leftInKept", keptDir: "C:\\kept\\P" })).toContain("C:\\kept\\P");
    expect(describePackError({ kind: "linkedIntoPack", path: "C:\\s\\L" })).toContain("C:\\s\\L");
  });

  it("does not fail on something that is not a backend error", () => {
    expect(describePackError(undefined)).toBe("No se pudo completar la operación.");
  });
});
