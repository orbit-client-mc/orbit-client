import { describe, expect, it } from "vitest";
import { hasSelection, importReducer, INITIAL_IMPORT_STATE, NOTHING, selectedSource } from "./import-state";
import type { ImportReport, ImportScan, ImportSource } from "./import-types";

function source(id: string, change: Partial<ImportSource> = {}): ImportSource {
  return {
    id,
    kind: "vanilla",
    name: id,
    folder: `C:/${id}`,
    usedBy: [],
    hasSettings: true,
    servers: 2,
    resourcePacks: [
      { name: "a.zip", bytes: 10, installed: false },
      { name: "b.zip", bytes: 20, installed: true },
      { name: "c.zip", bytes: 30, installed: false },
    ],
    ...change,
  };
}

const SCAN: ImportScan = { sources: [source("vanilla"), source("prism:a")], withoutFiles: [] };

const REPORT: ImportReport = {
  controlsImported: true,
  optionsImported: false,
  selectedPacksApplied: false,
  serversAdded: 0,
  packsCopied: 0,
  packsSkipped: 0,
  backupDir: null,
};

const loaded = importReducer(INITIAL_IMPORT_STATE, { type: "scanLoaded", scan: SCAN });

describe("importReducer", () => {
  it("picks the first source and nothing to import after a scan", () => {
    expect(selectedSource(loaded)?.id).toBe("vanilla");
    expect(loaded.selection).toEqual(NOTHING);
    expect(hasSelection(loaded.selection)).toBe(false);
  });

  it("starts the selection over when another source is picked", () => {
    const chosen = importReducer(loaded, { type: "selectionChanged", change: { controls: true } });

    const next = importReducer(chosen, { type: "sourcePicked", id: "prism:a" });

    expect(selectedSource(next)?.id).toBe("prism:a");
    expect(next.selection).toEqual(NOTHING);
  });

  it("adds and removes a pack", () => {
    const added = importReducer(loaded, { type: "packToggled", name: "a.zip", on: true });

    const removed = importReducer(added, { type: "packToggled", name: "a.zip", on: false });

    expect(added.selection.resourcePacks).toEqual(["a.zip"]);
    expect(removed.selection.resourcePacks).toEqual([]);
  });

  it("selects every pack the game does not have yet", () => {
    const all = importReducer(loaded, { type: "allPacksToggled", on: true });

    expect(all.selection.resourcePacks).toEqual(["a.zip", "c.zip"]);
    expect(importReducer(all, { type: "allPacksToggled", on: false }).selection.resourcePacks).toEqual([]);
  });

  it("keeps the picked source across a new scan while it is still there", () => {
    const picked = importReducer(loaded, { type: "sourcePicked", id: "prism:a" });
    const chosen = importReducer(picked, { type: "selectionChanged", change: { servers: true } });

    const rescanned = importReducer(chosen, { type: "scanLoaded", scan: SCAN });

    expect(selectedSource(rescanned)?.id).toBe("prism:a");
    expect(rescanned.selection.servers).toBe(true);
  });

  it("drops from the selection what a new scan no longer offers", () => {
    const chosen = importReducer(
      importReducer(loaded, { type: "allPacksToggled", on: true }),
      { type: "selectionChanged", change: { controls: true, options: true, servers: true } },
    );
    const emptier = source("vanilla", {
      hasSettings: false,
      servers: 0,
      resourcePacks: [{ name: "c.zip", bytes: 30, installed: false }],
    });

    const rescanned = importReducer(chosen, { type: "scanLoaded", scan: { sources: [emptier], withoutFiles: [] } });

    expect(rescanned.selection).toEqual({ ...NOTHING, resourcePacks: ["c.zip"] });
  });

  it("clears the selection and keeps the report after an import", () => {
    const chosen = importReducer(loaded, { type: "selectionChanged", change: { controls: true } });
    const running = importReducer(chosen, { type: "runStarted" });

    const done = importReducer(running, { type: "runSucceeded", report: REPORT });

    expect(running.running).toBe(true);
    expect(done.running).toBe(false);
    expect(done.report).toEqual(REPORT);
    expect(done.selection).toEqual(NOTHING);
  });

  it("keeps the selection after a failed import, to try again", () => {
    const chosen = importReducer(loaded, { type: "selectionChanged", change: { controls: true } });

    const failed = importReducer(chosen, { type: "runFailed", error: { kind: "gameRunning" } });

    expect(failed.selection.controls).toBe(true);
    expect(failed.error).toEqual({ kind: "gameRunning" });
  });

  it("forgets the last result when the selection changes", () => {
    const failed = importReducer(loaded, { type: "runFailed", error: { kind: "busy" } });

    const next = importReducer(failed, { type: "selectionChanged", change: { servers: true } });

    expect(next.error).toBeNull();
  });
});
