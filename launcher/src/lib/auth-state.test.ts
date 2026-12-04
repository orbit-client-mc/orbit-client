import { describe, expect, it } from "vitest";
import {
  type AuthAction,
  type AuthState,
  authReducer,
  INITIAL_AUTH_STATE,
  isLoginOpen,
  playGate,
  selectedAccount,
} from "./auth-state";
import type { AccountEntry, AccountList, PendingLogin } from "./auth-types";

const ana: AccountEntry = { uuid: "a".repeat(32), username: "Ana", addedAt: 1, needsSignIn: false };
const beto: AccountEntry = { uuid: "b".repeat(32), username: "Beto", addedAt: 2, needsSignIn: false };
const pending: PendingLogin = {
  userCode: "ABCD-EFGH",
  verificationUri: "https://www.microsoft.com/link",
  linkUri: "https://www.microsoft.com/link?otc=ABCD-EFGH",
  expiresIn: 900,
};

function list(accounts: AccountEntry[], selected: string | null): AccountList {
  return { accounts, selected };
}

function run(...actions: AuthAction[]): AuthState {
  return actions.reduce(authReducer, INITIAL_AUTH_STATE);
}

describe("loading accounts", () => {
  it("starts loading with no accounts and no login", () => {
    expect(INITIAL_AUTH_STATE.load).toBe("loading");
    expect(INITIAL_AUTH_STATE.accounts).toEqual([]);
    expect(INITIAL_AUTH_STATE.login.phase).toBe("idle");
  });

  it("holds the accounts once loaded", () => {
    const state = run({ type: "loaded", list: list([ana, beto], beto.uuid) });

    expect(state.load).toBe("ready");
    expect(state.accounts).toEqual([ana, beto]);
    expect(state.selected).toBe(beto.uuid);
  });

  it("records why the accounts could not be loaded", () => {
    const state = run({ type: "loadFailed", error: { kind: "storage", message: "x" } });

    expect(state.load).toBe("failed");
    expect(state.loadError).toEqual({ kind: "storage", message: "x" });
  });

  it("replaces the list after a change and forgets an earlier verification problem", () => {
    const state = run(
      { type: "loaded", list: list([ana], ana.uuid) },
      { type: "accountFailed", error: { kind: "network" } },
      { type: "listChanged", list: list([ana, beto], beto.uuid) },
    );

    expect(state.accounts).toHaveLength(2);
    expect(state.selected).toBe(beto.uuid);
    expect(state.accountError).toBeNull();
  });

  it("keeps a verification problem until the list is refreshed", () => {
    const state = run({ type: "loaded", list: list([ana], ana.uuid) }, { type: "accountFailed", error: { kind: "network" } });

    expect(state.accountError).toEqual({ kind: "network" });
  });
});

describe("the login dialog", () => {
  it("walks from starting to waiting for the player", () => {
    const state = run({ type: "loginStarting" }, { type: "loginWaiting", pending });

    expect(state.login).toEqual({ phase: "waiting", pending });
    expect(isLoginOpen(state)).toBe(true);
  });

  it("closes and adopts the new account list when the login succeeds", () => {
    const state = run(
      { type: "loaded", list: list([], null) },
      { type: "loginStarting" },
      { type: "loginWaiting", pending },
      { type: "loginSucceeded", list: list([ana], ana.uuid) },
    );

    expect(state.login.phase).toBe("idle");
    expect(state.accounts).toEqual([ana]);
    expect(isLoginOpen(state)).toBe(false);
  });

  it("shows the error when the code could not be requested", () => {
    const state = run({ type: "loginStarting" }, { type: "loginFailed", error: { kind: "network" } });

    expect(state.login).toEqual({ phase: "failed", error: { kind: "network" } });
    expect(isLoginOpen(state)).toBe(true);
  });

  it("shows the error when the player declines", () => {
    const state = run(
      { type: "loginStarting" },
      { type: "loginWaiting", pending },
      { type: "loginFailed", error: { kind: "declined" } },
    );

    expect(state.login).toEqual({ phase: "failed", error: { kind: "declined" } });
  });

  it("closes on cancel", () => {
    const state = run({ type: "loginStarting" }, { type: "loginWaiting", pending }, { type: "loginClosed" });

    expect(state.login.phase).toBe("idle");
  });

  it("ignores a code that arrives after the player already closed the dialog", () => {
    const state = run({ type: "loginStarting" }, { type: "loginClosed" }, { type: "loginWaiting", pending });

    expect(state.login.phase).toBe("idle");
  });

  it("ignores a failure that arrives after the dialog was closed", () => {
    const state = run({ type: "loginStarting" }, { type: "loginClosed" }, { type: "loginFailed", error: { kind: "declined" } });

    expect(state.login.phase).toBe("idle");
  });

  it("still adopts a new account that finished signing in just as the dialog was closed", () => {
    const state = run(
      { type: "loaded", list: list([], null) },
      { type: "loginStarting" },
      { type: "loginClosed" },
      { type: "loginSucceeded", list: list([ana], ana.uuid) },
    );

    expect(state.accounts).toEqual([ana]);
    expect(state.login.phase).toBe("idle");
  });
});

describe("selectedAccount", () => {
  it("is the selected account", () => {
    expect(selectedAccount(run({ type: "loaded", list: list([ana, beto], beto.uuid) }))).toEqual(beto);
  });

  it("falls back to the first account when none is selected", () => {
    expect(selectedAccount(run({ type: "loaded", list: list([ana, beto], null) }))).toEqual(ana);
  });

  it("falls back to the first account when the selected one is gone", () => {
    expect(selectedAccount(run({ type: "loaded", list: list([ana], "f".repeat(32)) }))).toEqual(ana);
  });

  it("is null when there are no accounts", () => {
    expect(selectedAccount(run({ type: "loaded", list: list([], null) }))).toBeNull();
  });
});

describe("playGate", () => {
  it("waits while the accounts load", () => {
    expect(playGate(INITIAL_AUTH_STATE)).toEqual({ kind: "loading" });
  });

  it("asks for an account on first run", () => {
    expect(playGate(run({ type: "loaded", list: list([], null) }))).toEqual({ kind: "needsAccount" });
  });

  it("is ready with a valid account", () => {
    expect(playGate(run({ type: "loaded", list: list([ana], ana.uuid) }))).toEqual({ kind: "ready", account: ana });
  });

  it("asks to sign in again when the saved login is no longer valid", () => {
    const expired = { ...ana, needsSignIn: true };

    expect(playGate(run({ type: "loaded", list: list([expired], expired.uuid) }))).toEqual({
      kind: "needsSignIn",
      account: expired,
    });
  });

  it("explains why when the accounts could not be read", () => {
    const error = { kind: "storage", message: "x" } as const;

    expect(playGate(run({ type: "loadFailed", error }))).toEqual({ kind: "unavailable", error });
  });
});
