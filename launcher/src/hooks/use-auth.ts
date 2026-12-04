import { useCallback, useEffect, useReducer } from "react";
import type { AuthApi } from "@/lib/auth-api";
import { toAuthError } from "@/lib/auth-error";
import {
  type AuthAction,
  type AuthState,
  authReducer,
  INITIAL_AUTH_STATE,
  type PlayGate,
  pickSelected,
  playGate,
  selectedAccount,
} from "@/lib/auth-state";
import type { AccountEntry, AccountList } from "@/lib/auth-types";

export interface AuthController {
  readonly state: AuthState;
  readonly gate: PlayGate;
  readonly account: AccountEntry | null;
  startLogin(): void;
  cancelLogin(): void;
  closeLoginError(): void;
  select(uuid: string): void;
  remove(uuid: string): void;
  /** Re-reads the accounts, for when something outside this hook changed them (a login Microsoft revoked). */
  refresh(): void;
}

/** Accounts and the Microsoft login, driven by `api`. Nothing here ever sees a token. */
export function useAuth(api: AuthApi): AuthController {
  const [state, dispatch] = useReducer(authReducer, INITIAL_AUTH_STATE);

  useEffect(() => {
    let active = true;
    let stopListening: (() => void) | undefined;
    api
      .onLoginEvent((event) => {
        if (!active) return;
        dispatch(
          event.status === "success"
            ? { type: "loginSucceeded", list: event.accounts }
            : { type: "loginFailed", error: event.error },
        );
      })
      .then((stop) => {
        if (active) stopListening = stop;
        else stop();
      })
      .catch((error: unknown) => {
        if (active) dispatch({ type: "loadFailed", error: toAuthError(error) });
      });
    return () => {
      active = false;
      stopListening?.();
    };
  }, [api]);

  useEffect(() => {
    let active = true;
    const run = async () => {
      try {
        const list = await api.accounts();
        if (!active) return;
        dispatch({ type: "loaded", list });
        await verifySelected(api, list, dispatch, () => active);
      } catch (error) {
        if (active) dispatch({ type: "loadFailed", error: toAuthError(error) });
      }
    };
    void run();
    return () => {
      active = false;
    };
  }, [api]);

  const startLogin = useCallback(() => {
    dispatch({ type: "loginStarting" });
    api.beginLogin().then(
      (pending) => dispatch({ type: "loginWaiting", pending }),
      (error: unknown) => dispatch({ type: "loginFailed", error: toAuthError(error) }),
    );
  }, [api]);

  const cancelLogin = useCallback(() => {
    dispatch({ type: "loginClosed" });
    // The dialog is already closed, so a failed cancel has nowhere to be shown. If the backend kept
    // the login alive it ends with an event, and a success is still adopted by the reducer.
    api.cancelLogin().catch(() => undefined);
  }, [api]);

  const closeLoginError = useCallback(() => dispatch({ type: "loginClosed" }), []);

  const select = useCallback(
    (uuid: string) => {
      api.select(uuid).then(
        (list) => {
          dispatch({ type: "listChanged", list });
          void verifySelected(api, list, dispatch, () => true);
        },
        (error: unknown) => dispatch({ type: "accountFailed", error: toAuthError(error) }),
      );
    },
    [api],
  );

  const remove = useCallback(
    (uuid: string) => {
      api.remove(uuid).then(
        (list) => dispatch({ type: "listChanged", list }),
        (error: unknown) => dispatch({ type: "accountFailed", error: toAuthError(error) }),
      );
    },
    [api],
  );

  const refresh = useCallback(() => {
    api.accounts().then(
      (list) => dispatch({ type: "listChanged", list }),
      (error: unknown) => dispatch({ type: "accountFailed", error: toAuthError(error) }),
    );
  }, [api]);

  return {
    state,
    gate: playGate(state),
    account: selectedAccount(state),
    startLogin,
    cancelLogin,
    closeLoginError,
    select,
    remove,
    refresh,
  };
}

/** Checks the selected account in the background so an expired login is found before Play is pressed. */
async function verifySelected(
  api: AuthApi,
  list: AccountList,
  dispatch: (action: AuthAction) => void,
  isCurrent: () => boolean,
): Promise<void> {
  const account = pickSelected(list);
  if (account === null || account.needsSignIn) return;
  try {
    const checked = await api.verify(account.uuid);
    if (isCurrent()) dispatch({ type: "listChanged", list: checked });
  } catch (error) {
    if (isCurrent()) dispatch({ type: "accountFailed", error: toAuthError(error) });
  }
}
