import { describe, expect, it } from "vitest";
import type { AuthError } from "./auth-types";
import { describeAuthError, toAuthError } from "./auth-error";

/** One example per kind; the mapped type makes this fail to compile when a kind is added. */
const EXAMPLES: { [K in AuthError["kind"]]: Extract<AuthError, { kind: K }> } = {
  notConfigured: { kind: "notConfigured" },
  network: { kind: "network" },
  declined: { kind: "declined" },
  codeExpired: { kind: "codeExpired" },
  signInRequired: { kind: "signInRequired" },
  providerRejected: { kind: "providerRejected", error: "invalid_client" },
  xboxNoAccount: { kind: "xboxNoAccount" },
  xboxCountryBlocked: { kind: "xboxCountryBlocked" },
  xboxAdultVerification: { kind: "xboxAdultVerification" },
  xboxChildAccount: { kind: "xboxChildAccount" },
  xstsRejected: { kind: "xstsRejected", code: 2148916238 },
  xboxRejected: { kind: "xboxRejected", status: 500 },
  minecraftLoginRejected: { kind: "minecraftLoginRejected", status: 429 },
  noMinecraft: { kind: "noMinecraft" },
  profileUnavailable: { kind: "profileUnavailable", status: 503 },
  unexpectedResponse: { kind: "unexpectedResponse", step: "profile" },
  secureStorageUnavailable: { kind: "secureStorageUnavailable" },
  secureStorage: { kind: "secureStorage", message: "access denied" },
  storage: { kind: "storage", message: "disk full" },
  accountNotFound: { kind: "accountNotFound" },
  loginInProgress: { kind: "loginInProgress" },
  cancelled: { kind: "cancelled" },
  internal: { kind: "internal", message: "boom" },
};

describe("describeAuthError", () => {
  it.each(Object.values(EXAMPLES))("explains $kind in Spanish without leaking a raw kind", (error) => {
    const view = describeAuthError(error);

    expect(view.message.length).toBeGreaterThan(10);
    expect(view.message).not.toContain(error.kind);
    expect(view.message).not.toContain("undefined");
  });

  it("lets the player retry what a retry can fix", () => {
    expect(describeAuthError(EXAMPLES.network).retryable).toBe(true);
    expect(describeAuthError(EXAMPLES.declined).retryable).toBe(true);
    expect(describeAuthError(EXAMPLES.codeExpired).retryable).toBe(true);
  });

  it("does not offer a retry for problems the player has to fix elsewhere", () => {
    expect(describeAuthError(EXAMPLES.noMinecraft).retryable).toBe(false);
    expect(describeAuthError(EXAMPLES.xboxNoAccount).retryable).toBe(false);
    expect(describeAuthError(EXAMPLES.xboxChildAccount).retryable).toBe(false);
    expect(describeAuthError(EXAMPLES.notConfigured).retryable).toBe(false);
  });

  it("names where to go for the account problems Microsoft reports", () => {
    expect(describeAuthError(EXAMPLES.xboxNoAccount).message).toContain("xbox.com");
    expect(describeAuthError(EXAMPLES.xboxAdultVerification).message).toContain("xbox.com");
    expect(describeAuthError(EXAMPLES.xboxChildAccount).message).toContain("familia");
  });

  it("keeps the technical detail apart from the message, for those who report the problem", () => {
    expect(describeAuthError(EXAMPLES.storage).detail).toBe("disk full");
    expect(describeAuthError(EXAMPLES.secureStorage).detail).toBe("access denied");
    expect(describeAuthError(EXAMPLES.internal).detail).toBe("boom");
    expect(describeAuthError(EXAMPLES.network).detail).toBeUndefined();
  });

  it("gives a 403 from Minecraft its own explanation: the application may not be approved yet", () => {
    const view = describeAuthError({ kind: "minecraftLoginRejected", status: 403 });

    expect(view.message).toContain("aplicación");
    expect(view.retryable).toBe(false);
  });

  it("includes the status code of other Minecraft rejections", () => {
    expect(describeAuthError(EXAMPLES.minecraftLoginRejected).message).toContain("429");
  });
});

describe("toAuthError", () => {
  it("passes through an error the backend serialized", () => {
    expect(toAuthError({ kind: "network" })).toEqual({ kind: "network" });
    expect(toAuthError({ kind: "xstsRejected", code: 5 })).toEqual({ kind: "xstsRejected", code: 5 });
  });

  it("wraps a plain string, which is how Tauri reports an IPC failure", () => {
    expect(toAuthError("command auth_accounts not found")).toEqual({
      kind: "internal",
      message: "command auth_accounts not found",
    });
  });

  it("wraps an Error with its message", () => {
    expect(toAuthError(new Error("offline"))).toEqual({ kind: "internal", message: "offline" });
  });

  it("does not trust an object with an unknown kind", () => {
    expect(toAuthError({ kind: "somethingNew" }).kind).toBe("internal");
    expect(toAuthError({ other: 1 }).kind).toBe("internal");
    expect(toAuthError(null).kind).toBe("internal");
    expect(toAuthError(undefined).kind).toBe("internal");
  });
});
