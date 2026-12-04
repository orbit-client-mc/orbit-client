import { describe, expect, it } from "vitest";
import type { PackSummary } from "./packs";
import {
  describeTarget,
  fixedChoice,
  isGameVersion,
  isPlayTarget,
  modeOfTarget,
  modeTarget,
  newestFirst,
  packIdOf,
  packTarget,
  takesMods,
  targetNote,
  targetOf,
  versionsOfMode,
} from "./targets";

const OFFERED = ["26.3", "26.1.2", "1.21.11", "1.20.1", "1.16.5"];

const PACK: PackSummary = {
  id: "1KVo5zza",
  name: "Fabulously Optimized",
  versionNumber: "12.3.0",
  minecraft: "1.21.11",
  iconUrl: null,
  problem: null,
};

describe("targets", () => {
  it("round-trips a target through its version and mode", () => {
    const choice = fixedChoice("26.1.2-vanilla");

    expect(targetOf(choice.version, choice.mode)).toBe("26.1.2-vanilla");
  });

  it("has nothing for a combination that does not work", () => {
    expect(targetOf("1.8.9", "fabric")).toBeNull();
    expect(targetOf("1.20.1", "orbit")).toBeNull();
    expect(targetOf("1.13.2", "vanilla")).toBeNull();
    expect(targetOf("26.1.2", "modpack")).toBeNull();
  });

  it("offers Orbit its two versions, and Vanilla and Fabric every one the launcher lists", () => {
    expect(versionsOfMode("orbit", OFFERED)).toEqual(["26.1.2", "1.8.9"]);
    expect(versionsOfMode("vanilla", OFFERED)).toEqual(OFFERED);
    expect(versionsOfMode("fabric", OFFERED)).toEqual(OFFERED);
  });

  it("knows a version it can play by its shape, the same as the backend", () => {
    for (const good of ["1.14", "1.14.4", "1.16.5", "1.20.1", "1.21.11", "26.1", "26.3"]) {
      expect(isGameVersion(good), good).toBe(true);
    }
    for (const wrong of [
      "1.13.2",
      "1.8.9",
      "2.0",
      "100.1",
      "01.20",
      "1.20.01",
      "1.20.1.1",
      "1.20.",
      "../1.20",
      "1.20-pre1",
      "24w14a",
      " 1.20",
      "",
    ]) {
      expect(isGameVersion(wrong), wrong).toBe(false);
    }
  });

  it("orders versions by their numbers, newest first, without repeats", () => {
    expect(newestFirst(["1.20.1", "26.1", "1.20", "1.9", "1.20.10", "26.1"])).toEqual([
      "26.1",
      "1.20.10",
      "1.20.1",
      "1.20",
      "1.9",
    ]);
  });

  it("says what Orbit brings on 26.1.2, and where plain Fabric takes mods from", () => {
    expect(targetNote("26.1.2-orbit", null)).toContain("Todavía no incluye nuestro mod");
    expect(targetNote("26.1.2-fabric", "C:\\i\\26.1.2-fabric")).toContain("C:\\i\\26.1.2-fabric\\mods");
    expect(targetNote("26.1.2-fabric", null)).toContain("carpeta mods");
    expect(targetNote("26.1.2-vanilla", null)).toBeNull();
    expect(targetNote("1.8.9-orbit", null)).toBeNull();
  });

  it("takes any version with Vanilla or Fabric, also one the list does not have right now", () => {
    expect(isPlayTarget("1.16.5-vanilla")).toBe(true);
    expect(isPlayTarget("1.20.1-fabric")).toBe(true);
    for (const wrong of ["1.20.1-orbit", "1.8.9-fabric", "../1.20-fabric", "1.20.1-forge", "-fabric"]) {
      expect(isPlayTarget(wrong), wrong).toBe(false);
    }
    expect(fixedChoice("1.20.1-fabric")).toEqual({ version: "1.20.1", mode: "fabric" });
    expect(describeTarget("1.16.5-vanilla", [])).toBe("Minecraft 1.16.5 · Vanilla");
    expect(takesMods("1.20.1-fabric")).toBe(true);
    expect(takesMods("1.20.1-vanilla")).toBe(false);
    expect(targetNote("1.20.1-fabric", "C:\\i")).toContain("C:\\i\\mods");
  });

  it("manages mods only where Fabric is on top", () => {
    expect(["26.1.2-orbit", "26.1.2-fabric"].every((t) => takesMods(t as never))).toBe(true);
    expect(takesMods("26.1.2-vanilla")).toBe(false);
    expect(takesMods("1.8.9-orbit")).toBe(false);
  });

  it("recognizes only the ids it has", () => {
    expect(isPlayTarget("1.8.9-orbit")).toBe(true);
    expect(isPlayTarget("toString")).toBe(false);
    expect(isPlayTarget(undefined)).toBe(false);
  });

  it("takes a modpack by its Modrinth id and nothing that only looks like one", () => {
    expect(isPlayTarget("pack:1KVo5zza")).toBe(true);
    for (const wrong of ["pack:", "pack:../x", "pack:a b", `pack:${"a".repeat(65)}`, "Pack:abc"]) {
      expect(isPlayTarget(wrong), wrong).toBe(false);
    }
    expect(packIdOf(packTarget("1KVo5zza"))).toBe("1KVo5zza");
    expect(packIdOf("26.1.2-orbit")).toBeNull();
  });

  it("manages the mods of any modpack", () => {
    expect(takesMods("pack:1KVo5zza")).toBe(true);
    expect(targetNote("pack:1KVo5zza", "C:\\i")).toBeNull();
  });

  it("describes a modpack by its Minecraft and its name, and manages without the list", () => {
    expect(modeOfTarget("pack:1KVo5zza")).toBe("modpack");
    expect(modeOfTarget("26.1.2-orbit")).toBe("orbit");
    expect(describeTarget("26.1.2-orbit", [])).toBe("Minecraft 26.1.2 · Orbit");
    expect(describeTarget("pack:1KVo5zza", [PACK])).toBe("Minecraft 1.21.11 · Fabulously Optimized");
    expect(describeTarget("pack:1KVo5zza", null)).toBe("Modpack");
    expect(describeTarget("pack:gone", [PACK])).toBe("Modpack");
  });

  it("leaves a modpack for a mode of its Minecraft, or the mode's own pick", () => {
    expect(modeTarget("pack:1KVo5zza", "1.21.11", "vanilla", OFFERED)).toBe("1.21.11-vanilla");
    expect(modeTarget("pack:x", "1.20.1", "fabric", OFFERED)).toBe("1.20.1-fabric");
    expect(modeTarget("pack:1KVo5zza", "1.21.11", "orbit", OFFERED)).toBe("26.1.2-orbit");
    expect(modeTarget("pack:gone", null, "orbit", OFFERED)).toBe("26.1.2-orbit");
    expect(modeTarget("pack:gone", null, "fabric", OFFERED)).toBe("26.3-fabric");
  });

  it("keeps the version when the mode picked has it, and otherwise takes one the mode has", () => {
    // The mode is picked first, so no mode is ever out of reach.
    expect(modeTarget("26.1.2-orbit", null, "fabric", OFFERED)).toBe("26.1.2-fabric");
    expect(modeTarget("1.16.5-fabric", null, "vanilla", OFFERED)).toBe("1.16.5-vanilla");
    // A version being played is a real one even while the list is the short, offline one.
    expect(modeTarget("1.16.5-fabric", null, "vanilla", ["26.1.2"])).toBe("1.16.5-vanilla");
    expect(modeTarget("1.8.9-orbit", null, "vanilla", OFFERED)).toBe("26.3-vanilla");
    expect(modeTarget("1.8.9-orbit", null, "orbit", OFFERED)).toBe("1.8.9-orbit");
    expect(modeTarget("26.1.2-vanilla", null, "orbit", OFFERED)).toBe("26.1.2-orbit");
    expect(modeTarget("1.20.1-fabric", null, "orbit", OFFERED)).toBe("26.1.2-orbit");
  });
});
