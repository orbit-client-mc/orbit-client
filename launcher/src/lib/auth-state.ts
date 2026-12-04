import type { AccountEntry, AccountList, AuthError, PendingLogin } from "./auth-types";

export type LoginState =
  | { readonly phase: "idle" }
  /** Asking Microsoft for a code. */
  | { readonly phase: "starting" }
  /** The code is on screen and the player is approving it in the browser. */
  | { readonly phase: "waiting"; readonly pending: PendingLogin }
  | { readonly phase: "failed"; readonly error: AuthError };

export interface AuthState {
  readonly load: "loading" | "ready" | "failed";
  readonly loadError: AuthError | null;
  readonly accounts: readonly AccountEntry[];
  readonly selected: string | null;
  readonly login: LoginState;
  /** Why the last account operation failed: the background check (no network, Microsoft down), a select or a removal. */
  readonly accountError: AuthError | null;
}

export type AuthAction =
  | { readonly type: "loaded"; readonly list: AccountList }
  | { readonly type: "loadFailed"; readonly error: AuthError }
  | { readonly type: "listChanged"; readonly list: AccountList }
  | { readonly type: "accountFailed"; readonly error: AuthError }
  | { readonly type: "loginStarting" }
  | { readonly type: "loginWaiting"; readonly pending: PendingLogin }
  | { readonly type: "loginSucceeded"; readonly list: AccountList }
  | { readonly type: "loginFailed"; readonly error: AuthError }
  | { readonly type: "loginClosed" };

export const INITIAL_AUTH_STATE: AuthState = {
  load: "loading",
  loadError: null,
  accounts: [],
  selected: null,
  login: { phase: "idle" },
  accountError: null,
};

export function authReducer(state: AuthState, action: AuthAction): AuthState {
  switch (action.type) {
    case "loaded":
      return { ...state, ...withList(action.list), load: "ready", loadError: null };
    case "loadFailed":
      return { ...state, load: "failed", loadError: action.error };
    case "listChanged":
      return { ...state, ...withList(action.list), accountError: null };
    case "accountFailed":
      return { ...state, accountError: action.error };
    case "loginStarting":
      return { ...state, login: { phase: "starting" } };
    case "loginWaiting":
      return state.login.phase === "starting" ? { ...state, login: { phase: "waiting", pending: action.pending } } : state;
    case "loginSucceeded":
      // Adopted even when the dialog was already closed: the account was added on the backend.
      return { ...state, ...withList(action.list), load: "ready", loadError: null, accountError: null, login: { phase: "idle" } };
    case "loginFailed":
      return isLoginOpen(state) ? { ...state, login: { phase: "failed", error: action.error } } : state;
    case "loginClosed":
      return { ...state, login: { phase: "idle" } };
  }
}

function withList(list: AccountList): Pick<AuthState, "accounts" | "selected"> {
  return { accounts: list.accounts, selected: list.selected };
}

export function isLoginOpen(state: AuthState): boolean {
  return state.login.phase !== "idle";
}

/** The selected account, or the first one when none is selected, so the player is never left without one. */
export function selectedAccount(state: AuthState): AccountEntry | null {
  return pickSelected(state);
}

/** Same rule for a list that has not been put into state yet. */
export function pickSelected(list: Pick<AccountList, "accounts" | "selected">): AccountEntry | null {
  return list.accounts.find((account) => account.uuid === list.selected) ?? list.accounts[0] ?? null;
}

/** What the Play button has to do right now. */
export type PlayGate =
  | { readonly kind: "loading" }
  | { readonly kind: "unavailable"; readonly error: AuthError }
  | { readonly kind: "needsAccount" }
  | { readonly kind: "needsSignIn"; readonly account: AccountEntry }
  | { readonly kind: "ready"; readonly account: AccountEntry };

export function playGate(state: AuthState): PlayGate {
  if (state.load === "loading") return { kind: "loading" };
  if (state.load === "failed" && state.loadError !== null) return { kind: "unavailable", error: state.loadError };
  const account = selectedAccount(state);
  if (account === null) return { kind: "needsAccount" };
  return account.needsSignIn ? { kind: "needsSignIn", account } : { kind: "ready", account };
}
