import type { AuthApi } from "./auth-api";
import type { AccountEntry, AccountList, AuthError, LoginEvent, PendingLogin } from "./auth-types";

/**
 * DEV ONLY: a scripted stand-in for the Rust backend, so the account UI can be driven in a browser.
 * Query parameters pick the scenario:
 *   ?auth=empty | expired | signed-in (default)   which accounts exist at start
 *   ?login=approve (default) | declined | stall   how a login ends (`stall` never ends)
 *   ?verify=network                               the background check fails with no connection
 */

const SIGNED_IN: AccountEntry = { uuid: "069a79f444e94726a5befca90e38aaf5", username: "enzotest123", addedAt: 1, needsSignIn: false };
const NEW_ACCOUNT: AccountEntry = { uuid: "11111111222233334444555566667777", username: "NuevoJugador", addedAt: 2, needsSignIn: false };
const PENDING: PendingLogin = {
  userCode: "ABCD-EFGH",
  verificationUri: "https://www.microsoft.com/link",
  linkUri: "https://www.microsoft.com/link?otc=ABCD-EFGH",
  expiresIn: 900,
};
const LOGIN_DELAY_MS = 2500;
const VERIFY_DELAY_MS = 400;

export function createFakeAuthApi(params: URLSearchParams): AuthApi {
  let accounts: readonly AccountEntry[] = initialAccounts(params.get("auth"));
  let selected: string | null = accounts[0]?.uuid ?? null;
  let timer: ReturnType<typeof setTimeout> | undefined;
  const handlers = new Set<(event: LoginEvent) => void>();

  const list = (): AccountList => ({ accounts, selected });
  const emit = (event: LoginEvent) => handlers.forEach((handler) => handler(event));
  const delay = (ms: number) => new Promise<void>((resolve) => setTimeout(resolve, ms));

  return {
    accounts: async () => list(),
    beginLogin: async () => {
      const outcome = params.get("login");
      if (outcome === "stall") return PENDING;
      timer = setTimeout(() => {
        timer = undefined;
        if (outcome === "declined") return emit({ status: "failed", error: { kind: "declined" } });
        accounts = [...accounts.filter((account) => account.uuid !== NEW_ACCOUNT.uuid), NEW_ACCOUNT];
        selected = NEW_ACCOUNT.uuid;
        emit({ status: "success", accounts: list() });
      }, LOGIN_DELAY_MS);
      return PENDING;
    },
    cancelLogin: async () => {
      const wasRunning = timer !== undefined;
      clearTimeout(timer);
      timer = undefined;
      return wasRunning;
    },
    select: async (uuid) => {
      selected = uuid;
      return list();
    },
    remove: async (uuid) => {
      accounts = accounts.filter((account) => account.uuid !== uuid);
      selected = accounts[0]?.uuid ?? null;
      return list();
    },
    verify: async () => {
      await delay(VERIFY_DELAY_MS);
      if (params.get("verify") === "network") throw { kind: "network" } satisfies AuthError;
      return list();
    },
    onLoginEvent: async (handler) => {
      handlers.add(handler);
      return () => handlers.delete(handler);
    },
    openLink: async () => undefined,
  };
}

function initialAccounts(scenario: string | null): readonly AccountEntry[] {
  switch (scenario) {
    case "empty":
      return [];
    case "expired":
      return [{ ...SIGNED_IN, username: "Ana", needsSignIn: true }];
    default:
      return [SIGNED_IN];
  }
}
