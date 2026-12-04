import { useCallback, useReducer, useRef } from "react";
import type { ImportApi } from "@/lib/import-api";
import { type ImportAction, type ImportState, importReducer, INITIAL_IMPORT_STATE } from "@/lib/import-state";
import { toImportError } from "@/lib/import-view";

export interface ImportController {
  readonly state: ImportState;
  /** Looks for other launchers again. */
  scan(): void;
  dispatch(action: ImportAction): void;
  /** Imports what is selected from the picked source. */
  run(): void;
}

/** Lives above the tabs, so an import in progress and its result survive changing tab. */
export function useImport(api: ImportApi): ImportController {
  const [state, dispatch] = useReducer(importReducer, INITIAL_IMPORT_STATE);
  const scanRequest = useRef(0);
  const isRunning = useRef(false);

  const scan = useCallback(() => {
    const request = ++scanRequest.current;
    dispatch({ type: "scanStarted" });
    api.scan().then(
      (found) => {
        if (request === scanRequest.current) dispatch({ type: "scanLoaded", scan: found });
      },
      (error: unknown) => {
        if (request === scanRequest.current) dispatch({ type: "scanFailed", error: toImportError(error) });
      },
    );
  }, [api]);

  const { sourceId, selection } = state;
  const run = useCallback(() => {
    if (sourceId === null || isRunning.current) return;
    isRunning.current = true;
    dispatch({ type: "runStarted" });
    api
      .run(sourceId, selection)
      .then(
        (report) => {
          dispatch({ type: "runSucceeded", report });
          // The packs just copied now show as already there.
          scan();
        },
        (error: unknown) => dispatch({ type: "runFailed", error: toImportError(error) }),
      )
      .finally(() => {
        isRunning.current = false;
      });
  }, [api, scan, sourceId, selection]);

  return { state, scan, dispatch, run };
}
