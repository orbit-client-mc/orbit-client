import { describe, expect, it } from "vitest";
import { checkedFailure, checkedUpdate, failureText } from "./update-api";

describe("the newer launcher", () => {
  it("is the version the backend named", () => {
    expect(checkedUpdate("0.1.2")).toBe("0.1.2");
    expect(checkedUpdate("1.20.300")).toBe("1.20.300");
  });

  it("is none when the backend names none or something that is not a version", () => {
    for (const wrong of [null, undefined, "", "0.2", "v0.2.0", "0.2.0-beta", "<b>0.2.0</b>", 2, {}]) {
      expect(checkedUpdate(wrong)).toBeNull();
    }
  });
});

describe("an update that did not happen", () => {
  it("keeps the reasons the player can act on", () => {
    expect(checkedFailure({ kind: "gameOpen" })).toEqual({ kind: "gameOpen" });
    expect(checkedFailure({ kind: "declined" })).toEqual({ kind: "declined" });
  });

  it("is a plain failure for anything else", () => {
    for (const other of [{ kind: "failed", message: "x" }, { kind: "other" }, "boom", null, undefined]) {
      expect(checkedFailure(other)).toEqual({ kind: "failed" });
    }
  });

  it("says what to do next", () => {
    expect(failureText({ kind: "gameOpen" })).toBe("Cierra el juego para actualizar.");
    expect(failureText({ kind: "declined" })).toBe("Hace falta aceptar el permiso de Windows.");
    expect(failureText({ kind: "failed" })).toBe("No se pudo actualizar.");
  });
});
