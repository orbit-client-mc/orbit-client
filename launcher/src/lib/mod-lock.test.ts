import { describe, expect, test } from "vitest";
import { modLock } from "./mod-lock";

describe("what an open game forbids", () => {
  test("nothing, while no game is open", () => {
    expect(modLock("idle", true)).toEqual({ canInstall: true, canEdit: true, note: null });
  });

  test("everything, while one is being opened", () => {
    for (const isInUse of [true, false]) {
      const lock = modLock("starting", isInUse);

      expect(lock.canInstall).toBe(false);
      expect(lock.canEdit).toBe(false);
      expect(lock.note).toContain("Se está abriendo");
    }
  });

  test("only disabling and removing, in the game that is open", () => {
    const lock = modLock("running", true);

    expect(lock.canInstall).toBe(true);
    expect(lock.canEdit).toBe(false);
    expect(lock.note).toContain("la próxima vez");
  });

  test("nothing, in another game than the open one", () => {
    expect(modLock("running", false)).toEqual({ canInstall: true, canEdit: true, note: null });
  });
});
