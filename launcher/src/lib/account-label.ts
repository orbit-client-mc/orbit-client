import type { AccountEntry, AuthError } from "./auth-types";

/** The line under the account name in the sidebar. */
export function accountSubtitle(account: AccountEntry, accountError: AuthError | null): string {
  if (account.needsSignIn) return "Vuelve a iniciar sesión";
  if (accountError === null) return "Cuenta Microsoft";
  return accountError.kind === "network" ? "Sin conexión con Microsoft" : "No se pudo comprobar la sesión";
}
