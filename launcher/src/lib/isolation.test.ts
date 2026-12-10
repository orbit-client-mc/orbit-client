import { describe, expect, it } from "vitest";
import { describeIsolationError, type IsolationError } from "./isolation";

describe("describeIsolationError", () => {
  it("says the setting stays off when the administrator prompt was declined", () => {
    expect(describeIsolationError({ kind: "declined" })).toContain("desactivado");
  });

  it("does not call it off when the prompt is declined for a setting that is already on", () => {
    const message = describeIsolationError({ kind: "declined" }, true);

    expect(message).toContain("administrador");
    expect(message).not.toContain("desactivado");
  });

  it("keeps the backend's reason for a failed setup", () => {
    expect(describeIsolationError({ kind: "failed", message: "os error 5" })).toContain("os error 5");
  });

  it("explains every kind the backend can send", () => {
    const all: readonly IsolationError[] = [
      { kind: "unsupported" },
      { kind: "declined" },
      { kind: "failed", message: "m" },
      { kind: "settings", error: { kind: "storage", message: "m" } },
    ];
    for (const error of all) {
      expect(describeIsolationError(error).length, error.kind).toBeGreaterThan(20);
    }
  });

  it("answers something readable for an IPC failure", () => {
    expect(describeIsolationError("ipc broke")).toContain("Inténtalo");
  });

  it("an unknown kind gets the general message instead of nothing", () => {
    const message = describeIsolationError({ kind: "somethingNew" });

    expect(message).toContain("Inténtalo");
  });
});
