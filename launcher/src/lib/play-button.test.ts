import { describe, expect, it } from "vitest";
import type { AccountEntry } from "./auth-types";
import { playButtonView } from "./play-button";

const account: AccountEntry = { uuid: "a".repeat(32), username: "Ana", addedAt: 1, needsSignIn: false };

describe("playButtonView with no game running", () => {
  it("is a disabled Play button while the accounts load", () => {
    expect(playButtonView({ kind: "loading" }, "idle")).toEqual({ label: "JUGAR", disabled: true, action: "none" });
  });

  it("asks a first-time player to sign in, and says why", () => {
    const view = playButtonView({ kind: "needsAccount" }, "idle");

    expect(view.label).toBe("INICIAR SESIÓN");
    expect(view.action).toBe("signIn");
    expect(view.disabled).toBe(false);
    expect(view.hint).toContain("Microsoft");
  });

  it("asks for a new sign-in when the saved one expired, naming the account", () => {
    const view = playButtonView({ kind: "needsSignIn", account: { ...account, needsSignIn: true } }, "idle");

    expect(view.label).toBe("INICIAR SESIÓN");
    expect(view.action).toBe("signIn");
    expect(view.hint).toContain("Ana");
  });

  it("plays when the account is valid", () => {
    expect(playButtonView({ kind: "ready", account }, "idle")).toEqual({ label: "JUGAR", disabled: false, action: "play" });
  });

  it("is disabled, with the reason, when the accounts cannot be read", () => {
    const view = playButtonView({ kind: "unavailable", error: { kind: "secureStorageUnavailable" } }, "idle");

    expect(view.disabled).toBe(true);
    expect(view.action).toBe("none");
    expect(view.hint).toContain("almacén seguro");
  });
});

describe("playButtonView with a version to download", () => {
  it("says it installs first", () => {
    const view = playButtonView({ kind: "ready", account }, "idle", { needsInstall: true, progress: null });

    expect(view).toMatchObject({ label: "INSTALAR Y JUGAR", action: "play", disabled: false });
  });

  it("can cancel while it downloads, and says how far it got", () => {
    const progress = { doneBytes: 120 * 1024 * 1024, totalBytes: 480 * 1024 * 1024 };

    const view = playButtonView({ kind: "ready", account }, "starting", { needsInstall: true, progress });

    expect(view).toEqual({ label: "CANCELAR", disabled: false, action: "stop", hint: "Descargando 120 de 480 MB (25 %)" });
  });

  it("is just starting once everything has arrived", () => {
    const progress = { doneBytes: 10, totalBytes: 10 };

    const view = playButtonView({ kind: "ready", account }, "starting", { needsInstall: false, progress });

    expect(view).toMatchObject({ label: "INICIANDO…", disabled: true });
  });
});

describe("playButtonView while a game is starting", () => {
  it("is disabled and says it is starting, so a second click cannot start another game", () => {
    const view = playButtonView({ kind: "ready", account }, "starting");

    expect(view).toMatchObject({ label: "INICIANDO…", disabled: true, action: "none" });
  });
});

describe("playButtonView while a game is running", () => {
  it("stops the game", () => {
    const view = playButtonView({ kind: "ready", account }, "running");

    expect(view).toMatchObject({ label: "DETENER", disabled: false, action: "stop" });
    expect(view.hint).toContain("en marcha");
  });

  it("still stops the game when the account's login expired meanwhile", () => {
    const view = playButtonView({ kind: "needsSignIn", account: { ...account, needsSignIn: true } }, "running");

    expect(view.action).toBe("stop");
  });
});
