import type { ImportFailure, ImportReport, ImportScan, ImportSelection, ImportSource } from "./import-types";

export const NOTHING: ImportSelection = { controls: false, options: false, servers: false, resourcePacks: [] };

export interface ImportState {
  /** `null` until the first search ends. */
  readonly scan: ImportScan | null;
  readonly scanError: ImportFailure | null;
  readonly scanning: boolean;
  readonly sourceId: string | null;
  readonly selection: ImportSelection;
  readonly running: boolean;
  /** How the last import ended; both clear when the player changes what to import. */
  readonly report: ImportReport | null;
  readonly error: ImportFailure | null;
}

export type ImportAction =
  | { readonly type: "scanStarted" }
  | { readonly type: "scanLoaded"; readonly scan: ImportScan }
  | { readonly type: "scanFailed"; readonly error: ImportFailure }
  | { readonly type: "sourcePicked"; readonly id: string }
  | { readonly type: "selectionChanged"; readonly change: Partial<ImportSelection> }
  | { readonly type: "packToggled"; readonly name: string; readonly on: boolean }
  | { readonly type: "allPacksToggled"; readonly on: boolean }
  | { readonly type: "runStarted" }
  | { readonly type: "runSucceeded"; readonly report: ImportReport }
  | { readonly type: "runFailed"; readonly error: ImportFailure };

export const INITIAL_IMPORT_STATE: ImportState = {
  scan: null,
  scanError: null,
  scanning: false,
  sourceId: null,
  selection: NOTHING,
  running: false,
  report: null,
  error: null,
};

export function selectedSource(state: ImportState): ImportSource | null {
  return state.scan?.sources.find((source) => source.id === state.sourceId) ?? null;
}

export function hasSelection(selection: ImportSelection): boolean {
  return selection.controls || selection.options || selection.servers || selection.resourcePacks.length > 0;
}

/** The packs the game folder does not have yet, which are the ones worth choosing. */
export function newPackNames(source: ImportSource): readonly string[] {
  return source.resourcePacks.filter((pack) => !pack.installed).map((pack) => pack.name);
}

/** What of a selection a source still offers. */
function stillOffered(selection: ImportSelection, source: ImportSource): ImportSelection {
  const packs = new Set(newPackNames(source));
  return {
    controls: selection.controls && source.hasSettings,
    options: selection.options && source.hasSettings,
    servers: selection.servers && source.servers > 0,
    resourcePacks: selection.resourcePacks.filter((name) => packs.has(name)),
  };
}

function withSelection(state: ImportState, change: Partial<ImportSelection>): ImportState {
  return { ...state, selection: { ...state.selection, ...change }, report: null, error: null };
}

export function importReducer(state: ImportState, action: ImportAction): ImportState {
  switch (action.type) {
    case "scanStarted":
      return { ...state, scanning: true, scanError: null };
    case "scanLoaded": {
      const same = action.scan.sources.find((source) => source.id === state.sourceId);
      return {
        ...state,
        scanning: false,
        scanError: null,
        scan: action.scan,
        sourceId: same?.id ?? action.scan.sources[0]?.id ?? null,
        selection: same === undefined ? NOTHING : stillOffered(state.selection, same),
      };
    }
    case "scanFailed":
      return { ...state, scanning: false, scanError: action.error };
    case "sourcePicked":
      return { ...state, sourceId: action.id, selection: NOTHING, report: null, error: null };
    case "selectionChanged":
      return withSelection(state, action.change);
    case "packToggled": {
      const others = state.selection.resourcePacks.filter((name) => name !== action.name);
      return withSelection(state, { resourcePacks: action.on ? [...others, action.name] : others });
    }
    case "allPacksToggled": {
      const source = selectedSource(state);
      return withSelection(state, { resourcePacks: action.on && source !== null ? newPackNames(source) : [] });
    }
    case "runStarted":
      return { ...state, running: true, report: null, error: null };
    case "runSucceeded":
      return { ...state, running: false, report: action.report, selection: NOTHING };
    case "runFailed":
      return { ...state, running: false, error: action.error };
  }
}
