import type { AuthError, AuthErrorKind } from "./auth-types";

export interface AuthErrorView {
  /** Written for the player: what happened and what to do. */
  readonly message: string;
  /** The backend's technical text, shown small so it can be copied into a bug report. */
  readonly detail?: string;
  /** Whether trying the same thing again can work. */
  readonly retryable: boolean;
}

const KNOWN_KINDS: ReadonlySet<AuthErrorKind> = new Set<AuthErrorKind>([
  "notConfigured",
  "network",
  "declined",
  "codeExpired",
  "signInRequired",
  "providerRejected",
  "xboxNoAccount",
  "xboxCountryBlocked",
  "xboxAdultVerification",
  "xboxChildAccount",
  "xstsRejected",
  "xboxRejected",
  "minecraftLoginRejected",
  "noMinecraft",
  "profileUnavailable",
  "unexpectedResponse",
  "secureStorageUnavailable",
  "secureStorage",
  "storage",
  "accountNotFound",
  "loginInProgress",
  "cancelled",
  "internal",
]);

const FORBIDDEN_BY_MINECRAFT = 403;

/** Turns whatever a rejected `invoke` carries into an `AuthError`. Tauri reports IPC failures as plain strings. */
export function toAuthError(raw: unknown): AuthError {
  if (isAuthError(raw)) return raw;
  if (raw instanceof Error) return { kind: "internal", message: raw.message };
  if (typeof raw === "string") return { kind: "internal", message: raw };
  return { kind: "internal", message: "Respuesta desconocida del launcher" };
}

function isAuthError(value: unknown): value is AuthError {
  if (typeof value !== "object" || value === null || !("kind" in value)) return false;
  return typeof value.kind === "string" && KNOWN_KINDS.has(value.kind as AuthErrorKind);
}

export function describeAuthError(error: AuthError): AuthErrorView {
  switch (error.kind) {
    case "notConfigured":
      return fixed("Esta versión del launcher no tiene configurado el inicio de sesión de Microsoft.");
    case "network":
      return retry("No se pudo conectar con Microsoft. Revisa tu conexión e inténtalo de nuevo.");
    case "declined":
      return retry("Rechazaste el inicio de sesión en el navegador. Si fue sin querer, vuelve a intentarlo.");
    case "codeExpired":
      return retry("El código caducó antes de que lo aprobaras. Genera uno nuevo.");
    case "signInRequired":
      return retry("Tu sesión ya no es válida. Vuelve a iniciar sesión.");
    case "providerRejected":
      return retry(`Microsoft rechazó el inicio de sesión (${error.error}). Inténtalo de nuevo.`);
    case "xboxNoAccount":
      return fixed("Esta cuenta de Microsoft no tiene perfil de Xbox. Crea uno en xbox.com y vuelve a intentarlo.");
    case "xboxCountryBlocked":
      return fixed("Xbox Live no está disponible en el país de esta cuenta, así que no se puede iniciar sesión con ella.");
    case "xboxAdultVerification":
      return fixed("Esta cuenta necesita verificar que eres adulto. Hazlo en xbox.com y vuelve a intentarlo.");
    case "xboxChildAccount":
      return fixed(
        "Una cuenta de menor debe formar parte de una familia de Microsoft. Un adulto tiene que añadirla en family.microsoft.com.",
      );
    case "xstsRejected":
      return retry(`Xbox rechazó el inicio de sesión (código ${error.code}). Inténtalo más tarde.`);
    case "xboxRejected":
      return retry(`Xbox Live rechazó el inicio de sesión (HTTP ${error.status}). Inténtalo más tarde.`);
    case "minecraftLoginRejected":
      return error.status === FORBIDDEN_BY_MINECRAFT
        ? fixed(
            "Minecraft no aceptó esta aplicación (HTTP 403). Si compilas el launcher tú, la aplicación de Microsoft todavía necesita aprobación para Minecraft.",
          )
        : retry(`Minecraft rechazó el inicio de sesión (HTTP ${error.status}). Inténtalo más tarde.`);
    case "noMinecraft":
      return fixed("Esta cuenta no tiene Minecraft: Java Edition. Compra el juego o inicia sesión con otra cuenta.");
    case "profileUnavailable":
      return retry(`No se pudo leer tu perfil de Minecraft (HTTP ${error.status}). Inténtalo de nuevo.`);
    case "unexpectedResponse":
      return retry(`Los servicios de inicio de sesión respondieron algo inesperado (paso: ${error.step}).`);
    case "secureStorageUnavailable":
      return fixed(
        "Este sistema no tiene un almacén seguro de credenciales, así que no se puede guardar tu sesión. En Linux, instala y arranca gnome-keyring o KWallet.",
      );
    case "secureStorage":
      return withDetail(
        retry("El almacén seguro de credenciales del sistema falló al guardar o leer tu sesión."),
        error.message,
      );
    case "storage":
      return withDetail(
        retry("No se pudieron leer o guardar los datos del launcher. Comprueba que tienes espacio y permisos."),
        error.message,
      );
    case "accountNotFound":
      return retry("Esa cuenta ya no está en el launcher.");
    case "loginInProgress":
      return retry("Ya hay un inicio de sesión en curso. Termínalo o cancélalo antes de empezar otro.");
    case "cancelled":
      return retry("Cancelaste el inicio de sesión.");
    case "internal":
      return withDetail(retry("Error interno del launcher. Inténtalo de nuevo."), error.message);
  }
}

function retry(message: string): AuthErrorView {
  return { message, retryable: true };
}

function fixed(message: string): AuthErrorView {
  return { message, retryable: false };
}

function withDetail(view: AuthErrorView, detail: string): AuthErrorView {
  return { ...view, detail };
}
