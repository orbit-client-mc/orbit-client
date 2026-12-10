/** What the backend says about isolating the game on this PC (`isolation_status`). */
export interface IsolationStatus {
  /** Isolation exists here (Windows only). */
  readonly supported: boolean;
  /** Turning it on shows Windows' administrator prompt first. */
  readonly needsAdminSetup: boolean;
}

/** Why `isolation_set` failed, as the backend serializes it. */
export type IsolationError =
  | { readonly kind: "unsupported" }
  | { readonly kind: "declined" }
  | { readonly kind: "failed"; readonly message: string }
  | { readonly kind: "settings"; readonly error: unknown };

const KINDS: ReadonlySet<string> = new Set<IsolationError["kind"]>(["unsupported", "declined", "failed", "settings"]);

function isIsolationError(value: unknown): value is IsolationError {
  return (
    typeof value === "object" &&
    value !== null &&
    "kind" in value &&
    typeof value.kind === "string" &&
    KINDS.has(value.kind) &&
    (value.kind !== "failed" || ("message" in value && typeof value.message === "string"))
  );
}

/**
 * What to tell the player when turning isolation on or off did not happen. `isAlreadyOn` is for
 * preparing a PC whose setting is saved on, which a refusal leaves as it is.
 */
export function describeIsolationError(error: unknown, isAlreadyOn = false): string {
  if (!isIsolationError(error)) return "No se pudo cambiar el aislamiento. Inténtalo de nuevo.";
  switch (error.kind) {
    case "unsupported":
      return "El aislamiento solo está disponible en Windows.";
    case "declined":
      return isAlreadyOn
        ? "Sin el permiso de administrador no se puede preparar el aislamiento."
        : "Sin el permiso de administrador no se puede preparar el aislamiento. Sigue desactivado.";
    case "failed":
      return `No se pudo preparar el aislamiento: ${error.message}`;
    case "settings":
      return "No se pudo guardar el ajuste de aislamiento, así que no cambió. Inténtalo de nuevo.";
  }
}
