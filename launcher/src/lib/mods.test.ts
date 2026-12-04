import { describe, expect, it } from "vitest";
import {
  createLatest,
  describeAdded,
  describeModsError,
  describeSource,
  type InstalledMod,
  installedProjects,
  mergePages,
  type ModHit,
} from "./mods";

const mod: InstalledMod = {
  file: "a.jar",
  source: "modrinth",
  projectId: "A",
  versionId: "A1",
  enabled: true,
  present: true,
  dependency: false,
  toggleable: true,
  removable: true,
};

const hit = (projectId: string): ModHit => ({
  projectId,
  slug: projectId,
  title: projectId,
  author: "x",
  description: "",
  downloads: 1,
  iconUrl: null,
});

describe("describeModsError", () => {
  it("names the mods involved", () => {
    expect(describeModsError({ kind: "incompatible", name: "Uno", with: "Dos" })).toContain("Uno");
    expect(describeModsError({ kind: "versionConflict", name: "Sodium" })).toContain("Sodium");
  });

  it("still says something about an error it does not know", () => {
    expect(describeModsError("boom")).toBe("No se pudo completar la operación.");
  });
});

describe("describeAdded", () => {
  it("counts the requirements and warns about what needs attention", () => {
    const text = describeAdded({
      files: ["a.jar", "b.jar"],
      disabledDependencies: ["c.jar"],
      prereleases: ["b.jar"],
    });

    expect(text).toContain("a.jar y 1 dependencia.");
    expect(text).toContain("de prueba: b.jar");
    expect(text).toContain("desactivados: c.jar");
  });
});

describe("describeSource", () => {
  it("tells an included mod that is not downloaded yet from a file that disappeared", () => {
    expect(describeSource({ ...mod, source: "base", present: false })).toBe("Incluido en Orbit · se descarga al jugar");
    expect(describeSource({ ...mod, present: false, dependency: true })).toBe("Modrinth · dependencia · falta el archivo");
    expect(describeSource({ ...mod, source: "local" })).toBe("Local");
    expect(describeSource({ ...mod, source: "pack" })).toBe("Incluido en el modpack");
  });
});

describe("installedProjects", () => {
  it("counts what is there and what Orbit will bring, not a file that disappeared", () => {
    const projects = installedProjects([
      mod,
      { ...mod, projectId: "BASE", source: "base", present: false },
      { ...mod, projectId: "GONE", present: false },
      { ...mod, projectId: null, source: "local" },
    ]);

    expect([...projects]).toEqual(["A", "BASE"]);
  });
});

describe("mergePages", () => {
  it("appends the next page without repeating a project", () => {
    const merged = mergePages(
      { hits: [hit("A"), hit("B")], total: 3, offset: 0 },
      { hits: [hit("B"), hit("C")], total: 3, offset: 20 },
    );

    expect(merged.hits.map((h) => h.projectId)).toEqual(["A", "B", "C"]);
    expect(merged.offset).toBe(20);
  });
});

describe("createLatest", () => {
  it("drops the answer of a request that another one replaced", () => {
    const next = createLatest();
    const first = next();
    const second = next();

    expect(first()).toBe(false);
    expect(second()).toBe(true);
  });
});
