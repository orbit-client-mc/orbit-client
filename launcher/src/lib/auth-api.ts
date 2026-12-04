import { invoke, isTauri } from "@tauri-apps/api/core";
import { listen } from "@tauri-apps/api/event";
import { openUrl } from "@tauri-apps/plugin-opener";
import type { AccountList, LoginEvent, PendingLogin } from "./auth-types";

/**
 * The launcher's account backend. Every method rejects with the backend's serialized `AuthError`
 * (or a string for an IPC failure); callers normalize with `toAuthError`.
 */
export interface AuthApi {
  accounts(): Promise<AccountList>;
  /** Asks Microsoft for a login code. The outcome arrives later through `onLoginEvent`. */
  beginLogin(): Promise<PendingLogin>;
  cancelLogin(): Promise<boolean>;
  select(uuid: string): Promise<AccountList>;
  remove(uuid: string): Promise<AccountList>;
  /** Checks the account can still start a session; a revoked login shows up as `needsSignIn`. */
  verify(uuid: string): Promise<AccountList>;
  /** Resolves to a function that stops listening. */
  onLoginEvent(handler: (event: LoginEvent) => void): Promise<() => void>;
  openLink(url: string): Promise<void>;
}

const LOGIN_EVENT = "auth:login";

export const tauriAuthApi: AuthApi = {
  accounts: () => invoke<AccountList>("auth_accounts"),
  beginLogin: () => invoke<PendingLogin>("auth_login_begin"),
  cancelLogin: () => invoke<boolean>("auth_login_cancel"),
  select: (uuid) => invoke<AccountList>("auth_select", { uuid }),
  remove: (uuid) => invoke<AccountList>("auth_remove", { uuid }),
  verify: (uuid) => invoke<AccountList>("auth_verify", { uuid }),
  onLoginEvent: (handler) => listen<LoginEvent>(LOGIN_EVENT, (event) => handler(event.payload)),
  openLink: (url) => openUrl(url),
};

/**
 * The real backend inside the app. In `pnpm dev` opened in a plain browser there is no backend, so a
 * scripted fake stands in (never part of a production build).
 */
export async function resolveAuthApi(): Promise<AuthApi> {
  if (import.meta.env.DEV && !isTauri()) {
    const { createFakeAuthApi } = await import("./auth-api.fake");
    return createFakeAuthApi(new URLSearchParams(window.location.search));
  }
  return tauriAuthApi;
}
