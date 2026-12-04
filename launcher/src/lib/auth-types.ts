/**
 * What the Rust side sends the UI about accounts. Mirrors `AccountEntry`, `AccountList`,
 * `PendingLogin` and `AuthError` in `src-tauri/src/auth`. No token ever crosses this boundary.
 */

export interface AccountEntry {
  readonly uuid: string;
  readonly username: string;
  /** Unix seconds. */
  readonly addedAt: number;
  /** The saved login was revoked or its secret is missing: the player has to sign in again. */
  readonly needsSignIn: boolean;
}

export interface AccountList {
  readonly accounts: readonly AccountEntry[];
  readonly selected: string | null;
}

/** What the player has to do to approve a login in the browser. */
export interface PendingLogin {
  readonly userCode: string;
  readonly verificationUri: string;
  /** `microsoft.com/link` with the code already filled in. */
  readonly linkUri: string;
  readonly expiresIn: number;
}

/** Serialized by the backend as `{ kind, ...details }`; the UI owns the wording. */
export type AuthError =
  | { readonly kind: "notConfigured" }
  | { readonly kind: "network" }
  | { readonly kind: "declined" }
  | { readonly kind: "codeExpired" }
  | { readonly kind: "signInRequired" }
  | { readonly kind: "providerRejected"; readonly error: string }
  | { readonly kind: "xboxNoAccount" }
  | { readonly kind: "xboxCountryBlocked" }
  | { readonly kind: "xboxAdultVerification" }
  | { readonly kind: "xboxChildAccount" }
  | { readonly kind: "xstsRejected"; readonly code: number }
  | { readonly kind: "xboxRejected"; readonly status: number }
  | { readonly kind: "minecraftLoginRejected"; readonly status: number }
  | { readonly kind: "noMinecraft" }
  | { readonly kind: "profileUnavailable"; readonly status: number }
  | { readonly kind: "unexpectedResponse"; readonly step: string }
  | { readonly kind: "secureStorageUnavailable" }
  | { readonly kind: "secureStorage"; readonly message: string }
  | { readonly kind: "storage"; readonly message: string }
  | { readonly kind: "accountNotFound" }
  | { readonly kind: "loginInProgress" }
  | { readonly kind: "cancelled" }
  | { readonly kind: "internal"; readonly message: string };

export type AuthErrorKind = AuthError["kind"];

/** The `auth:login` event: how the login started by `auth_login_begin` ended. */
export type LoginEvent =
  | { readonly status: "success"; readonly accounts: AccountList }
  | { readonly status: "failed"; readonly error: AuthError };
