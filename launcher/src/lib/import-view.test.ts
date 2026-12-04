import { describe, expect, it } from "vitest";
import type { ImportReport } from "./import-types";
import { describeImportError, displayPackName, formatBytes, reportLines, toImportError } from "./import-view";

const NOTHING_DONE: ImportReport = {
  controlsImported: false,
  optionsImported: false,
  selectedPacksApplied: false,
  serversAdded: 0,
  packsCopied: 0,
  packsSkipped: 0,
  backupDir: null,
};

describe("displayPackName", () => {
  it("drops the colour codes, the extension and the padding", () => {
    expect(displayPackName("!      §f§o§lMI§7§o§lR§8AI §6256x.zip")).toBe("! MIRAI 256x");
  });

  it("keeps the file name when nothing readable is left", () => {
    expect(displayPackName("§a.zip")).toBe("§a.zip");
  });
});

describe("formatBytes", () => {
  it("uses the unit that reads best", () => {
    expect(formatBytes(900)).toBe("1 KB");
    expect(formatBytes(1_572_864)).toBe("1,5 MB");
    expect(formatBytes(453_000_000)).toBe("432 MB");
    expect(formatBytes(2_147_483_648)).toBe("2 GB");
  });
});

describe("reportLines", () => {
  it("says what changed", () => {
    const lines = reportLines({
      ...NOTHING_DONE,
      controlsImported: true,
      serversAdded: 1,
      packsCopied: 2,
      packsSkipped: 1,
    });

    expect(lines).toEqual([
      "Controles importados.",
      "1 servidor añadido.",
      "2 resource packs copiados.",
      "1 ya estaba y no se ha tocado.",
    ]);
  });

  it("says whether the source's active pack came along", () => {
    expect(reportLines({ ...NOTHING_DONE, optionsImported: true })).toEqual([
      "Ajustes del juego importados.",
      "El resource pack activo no ha cambiado.",
    ]);
    expect(reportLines({ ...NOTHING_DONE, optionsImported: true, selectedPacksApplied: true })).toEqual([
      "Ajustes del juego importados.",
      "El resource pack activo es ahora el del origen.",
    ]);
  });

  it("says there was nothing new", () => {
    expect(reportLines(NOTHING_DONE)).toEqual(["No había nada nuevo que importar."]);
  });
});

describe("toImportError", () => {
  it("keeps a backend error and wraps anything else", () => {
    expect(toImportError({ kind: "gameRunning" })).toEqual({ kind: "gameRunning" });
    expect(toImportError("boom")).toEqual({ kind: "unknown", message: "boom" });
    expect(toImportError({ kind: "nope" }).kind).toBe("unknown");
  });
});

describe("describeImportError", () => {
  it("says which server list is broken", () => {
    expect(describeImportError({ kind: "invalidServers", which: "instance" }).message).toContain("del cliente");
    expect(describeImportError({ kind: "invalidServers", which: "source" }).message).toContain("del origen");
  });

  it("keeps the technical text apart", () => {
    expect(describeImportError({ kind: "io", message: "disk full" }).detail).toBe("disk full");
  });
});
