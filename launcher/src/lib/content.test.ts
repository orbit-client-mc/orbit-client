import { describe, expect, test } from "vitest";
import {
  describeDate,
  destinationType,
  destinationsOfType,
  minecraftsOf,
  modrinthPageUrl,
  pickDestination,
  playsOn,
  type ProjectVersion,
  recommendedVersion,
  switchDestination,
  versionLabel,
  versionsFor,
} from "./content";
import type { PackSummary } from "./packs";

const version = (id: string, over: Partial<ProjectVersion> = {}): ProjectVersion => ({
  id,
  number: `${id}-number`,
  name: `Name ${id}`,
  channel: "release",
  minecraft: ["26.1.2"],
  published: "2026-11-25T00:08:28Z",
  downloads: 1,
  ...over,
});

const pack = (id: string, over: Partial<PackSummary> = {}): PackSummary => ({
  id,
  name: `Pack ${id}`,
  versionNumber: "1.0",
  minecraft: "1.21.11",
  iconUrl: null,
  problem: null,
  ...over,
});

describe("versions", () => {
  const versions = [
    version("beta", { channel: "beta" }),
    version("old"),
    version("other", { minecraft: ["1.21.11"] }),
  ];

  test("keeps those that run on the Minecraft asked for", () => {
    expect(versionsFor(versions, "26.1.2").map((v) => v.id)).toEqual(["beta", "old"]);
    expect(versionsFor(versions, null)).toHaveLength(3);
  });

  test("recommends the newest release over a newer beta", () => {
    expect(recommendedVersion(versions, "26.1.2")?.id).toBe("old");
  });

  test("recommends the newest of any kind without a release", () => {
    const betas = [version("b2", { channel: "beta" }), version("b1", { channel: "alpha" })];

    expect(recommendedVersion(betas, "26.1.2")?.id).toBe("b2");
  });

  test("recommends nothing when no version runs there", () => {
    expect(recommendedVersion(versions, "1.8.9")).toBeNull();
  });

  test("tells whether a project can go to a Minecraft", () => {
    expect(playsOn(versions, "1.21.11")).toBe(true);
    expect(playsOn(versions, "1.8.9")).toBe(false);
  });

  test("names a version by its number, then its name, then its id", () => {
    expect(versionLabel(version("a"))).toBe("a-number");
    expect(versionLabel(version("a", { number: "" }))).toBe("Name a");
    expect(versionLabel(version("a", { number: "", name: " " }))).toBe("a");
  });
});

describe("destinations", () => {
  const packs = [pack("AAA"), pack("BAD", { problem: "corrupt", name: null, minecraft: null })];
  const OFFERED = ["26.3", "26.1.2", "1.21.11", "1.20.1"];
  const triples = (all: readonly { target: string; minecraft: string; label: string }[]) =>
    all.map((d) => [d.target, d.minecraft, d.label]);

  test("offers, for each type, its versions: Orbit one, Fabric all, and each playable modpack", () => {
    expect(triples(destinationsOfType("orbit", OFFERED, packs))).toEqual([["26.1.2-orbit", "26.1.2", "Orbit"]]);
    expect(destinationsOfType("fabric", OFFERED, packs).map((d) => d.target)).toEqual([
      "26.3-fabric",
      "26.1.2-fabric",
      "1.21.11-fabric",
      "1.20.1-fabric",
    ]);
    expect(triples(destinationsOfType("modpack", OFFERED, packs))).toEqual([["pack:AAA", "1.21.11", "Pack AAA"]]);
  });

  test("keeps the Minecraft when the type picked has it", () => {
    const pack = pickDestination("pack:AAA", "1.8.9-orbit", packs)!;
    const orbit = pickDestination("26.1.2-orbit", "1.8.9-orbit", packs)!;

    expect(destinationType(pack)).toBe("modpack");
    expect(switchDestination("fabric", pack, OFFERED, packs)?.target).toBe("1.21.11-fabric");
    expect(switchDestination("fabric", orbit, OFFERED, packs)?.target).toBe("26.1.2-fabric");
    expect(destinationType(switchDestination("orbit", pack, OFFERED, packs)!)).toBe("orbit");
    // No pack is for 26.1.2: the first there is.
    expect(switchDestination("modpack", orbit, OFFERED, packs)?.target).toBe("pack:AAA");
    expect(switchDestination("modpack", orbit, OFFERED, [])).toBeNull();
  });

  test("follows what Play launches until the player picks another", () => {
    expect(pickDestination(null, "pack:AAA", packs)?.target).toBe("pack:AAA");
    expect(pickDestination("26.1.2-fabric", "pack:AAA", packs)?.target).toBe("26.1.2-fabric");
    expect(pickDestination(null, "1.20.1-fabric", packs)).toEqual({
      target: "1.20.1-fabric",
      label: "Fabric",
      minecraft: "1.20.1",
    });
  });

  test("falls back to Orbit from what takes no mods and from a pack that is gone", () => {
    expect(pickDestination(null, "1.8.9-orbit", packs)?.target).toBe("26.1.2-orbit");
    expect(pickDestination(null, "1.20.1-vanilla", packs)?.target).toBe("26.1.2-orbit");
    expect(pickDestination("pack:GONE", "26.1.2-fabric", packs)?.target).toBe("26.1.2-fabric");
  });

  test("waits for the packs before giving up on a pack", () => {
    expect(pickDestination(null, "pack:AAA", null)).toBeNull();
    expect(pickDestination("26.1.2-fabric", "pack:AAA", null)?.target).toBe("26.1.2-fabric");
  });

  test("lists the Minecraft versions a project has files for, newest first", () => {
    const some = [
      version("a", { minecraft: ["1.20", "1.20.1"] }),
      version("b", { minecraft: ["26.1.2", "1.20.1"] }),
    ];

    expect(minecraftsOf(some)).toEqual(["26.1.2", "1.20.1", "1.20"]);
    expect(minecraftsOf([])).toEqual([]);
  });
});

describe("words", () => {
  test("writes a date the short way, and nothing for what is not one", () => {
    expect(describeDate("2026-11-25T12:00:00Z")).toBe("25 nov 2026");
    expect(describeDate("")).toBe("");
    expect(describeDate("yesterday")).toBe("");
  });

  test("builds the address of a project's page from its id", () => {
    expect(modrinthPageUrl("AANobbMI")).toBe("https://modrinth.com/project/AANobbMI");
  });
});
