import { describe, expect, it } from "vitest";
import { accountSubtitle } from "./account-label";
import type { AccountEntry } from "./auth-types";

const account: AccountEntry = { uuid: "a".repeat(32), username: "Ana", addedAt: 1, needsSignIn: false };

describe("accountSubtitle", () => {
  it("says what kind of account it is when all is well", () => {
    expect(accountSubtitle(account, null)).toBe("Cuenta Microsoft");
  });

  it("asks to sign in again when the saved login stopped working", () => {
    expect(accountSubtitle({ ...account, needsSignIn: true }, null)).toBe("Vuelve a iniciar sesión");
  });

  it("says there is no connection when the background check could not reach Microsoft", () => {
    expect(accountSubtitle(account, { kind: "network" })).toBe("Sin conexión con Microsoft");
  });

  it("says the session could not be checked for any other failure", () => {
    expect(accountSubtitle(account, { kind: "internal", message: "x" })).toBe("No se pudo comprobar la sesión");
  });

  it("puts a needed sign-in before a failed check", () => {
    expect(accountSubtitle({ ...account, needsSignIn: true }, { kind: "network" })).toBe("Vuelve a iniciar sesión");
  });
});
