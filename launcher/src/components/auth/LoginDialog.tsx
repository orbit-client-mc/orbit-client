import { Check, Copy, ExternalLink } from "lucide-react";
import { type ReactNode, useState } from "react";
import { OrbitSpinner } from "@/components/OrbitSpinner";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { useCopy } from "@/hooks/use-copy";
import { describeAuthError, toAuthError } from "@/lib/auth-error";
import type { LoginState } from "@/lib/auth-state";
import type { AuthError, PendingLogin } from "@/lib/auth-types";

interface LoginDialogProps {
  readonly login: LoginState;
  /** Closes the dialog and stops the login in progress. */
  readonly onCancel: () => void;
  /** Closes the dialog after an error. */
  readonly onClose: () => void;
  readonly onRetry: () => void;
  readonly onOpenLink: (url: string) => Promise<void>;
}

export function LoginDialog({ login, onCancel, onClose, onRetry, onOpenLink }: LoginDialogProps) {
  const dismiss = login.phase === "failed" ? onClose : onCancel;
  return (
    <Dialog open={login.phase !== "idle"} onOpenChange={(open) => !open && dismiss()}>
      <DialogContent className="sm:max-w-md" aria-describedby="login-description">
        <DialogHeader>
          <DialogTitle>Iniciar sesión con Microsoft</DialogTitle>
          <DialogDescription id="login-description">{describePhase(login)}</DialogDescription>
        </DialogHeader>
        {login.phase === "starting" ? <Starting /> : null}
        {login.phase === "waiting" ? <Waiting pending={login.pending} onOpenLink={onOpenLink} /> : null}
        {login.phase === "failed" ? <Failed error={login.error} /> : null}
        <DialogFooter>
          {login.phase === "failed" ? (
            <>
              <Button variant="outline" onClick={onClose}>
                Cerrar
              </Button>
              {describeAuthError(login.error).retryable ? <Button onClick={onRetry}>Reintentar</Button> : null}
            </>
          ) : (
            <Button variant="outline" onClick={onCancel}>
              Cancelar
            </Button>
          )}
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}

function describePhase(login: LoginState): string {
  switch (login.phase) {
    case "failed":
      return "No se pudo completar el inicio de sesión.";
    case "waiting":
      return "Apruébalo en el navegador. Tu contraseña la escribes en la página de Microsoft, nunca aquí.";
    default:
      return "Conectando con Microsoft…";
  }
}

function Starting() {
  return (
    <p role="status" className="flex items-center gap-2 text-sm text-muted-foreground">
      <OrbitSpinner />
      Pidiendo un código a Microsoft…
    </p>
  );
}

function Waiting({ pending, onOpenLink }: { readonly pending: PendingLogin; readonly onOpenLink: LoginDialogProps["onOpenLink"] }) {
  const { copied, copy } = useCopy();
  const [openError, setOpenError] = useState<AuthError | null>(null);
  const link = displayLink(pending.verificationUri);

  async function open() {
    try {
      setOpenError(null);
      await onOpenLink(pending.linkUri);
    } catch (error) {
      setOpenError(toAuthError(error));
    }
  }

  return (
    <div>
      <ol className="divide-y divide-border border-y border-border">
        <Step number={1} title="Abre la página de Microsoft">
          <Button onClick={open} className="mt-2">
            <ExternalLink aria-hidden />
            Abrir {link}
          </Button>
          {openError !== null ? (
            <p role="alert" className="mt-2 text-sm text-destructive">
              No se pudo abrir el navegador. Ve a {link} y escribe el código.
            </p>
          ) : null}
        </Step>
        <Step number={2} title="Escribe este código si te lo pide">
          <div className="mt-2 flex items-center gap-3">
            <code className="font-mono text-2xl font-medium tracking-[0.16em]">{pending.userCode}</code>
            <Button variant="outline" size="sm" onClick={() => copy(pending.userCode)}>
              {copied ? <Check aria-hidden /> : <Copy aria-hidden />}
              {copied ? "Copiado" : "Copiar"}
            </Button>
          </div>
        </Step>
        <Step number={3} title="Aprueba el inicio de sesión">
          <p className="mt-0.5 text-muted-foreground">Esta ventana se cierra sola cuando termines.</p>
        </Step>
      </ol>
      <p role="status" className="mt-4 flex items-center gap-2 text-sm text-muted-foreground">
        <span aria-hidden className="size-2 rounded-full bg-success motion-safe:animate-pulse" />
        Esperando tu aprobación…
      </p>
    </div>
  );
}

function Step({ number, title, children }: { readonly number: number; readonly title: string; readonly children: ReactNode }) {
  return (
    <li className="flex gap-4 py-3.5">
      <span aria-hidden className="w-4 pt-0.5 font-mono text-xs text-muted-foreground tabular-nums">
        {number}
      </span>
      <div className="min-w-0 flex-1">
        <p className="font-medium">{title}</p>
        {children}
      </div>
    </li>
  );
}

function Failed({ error }: { readonly error: AuthError }) {
  const view = describeAuthError(error);
  return (
    <div role="alert" className="border-y border-border py-3.5">
      <p className="text-destructive">{view.message}</p>
      {view.detail !== undefined ? <p className="mt-2 font-mono text-xs break-all text-muted-foreground">{view.detail}</p> : null}
    </div>
  );
}

/** `https://www.microsoft.com/link` -> `microsoft.com/link`. */
function displayLink(uri: string): string {
  try {
    const { host, pathname } = new URL(uri);
    return `${host.replace(/^www\./, "")}${pathname === "/" ? "" : pathname}`;
  } catch {
    return uri;
  }
}
