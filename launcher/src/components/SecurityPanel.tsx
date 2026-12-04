import { TriangleAlert } from "lucide-react";
import { useEffect, useState } from "react";
import { Switch } from "@/components/ui/switch";
import type { IsolationStatus } from "@/lib/isolation";
import { cn } from "@/lib/utils";
import { GroupHeading } from "./java/GroupHeading";
import { TwoColumns } from "./TwoColumns";

interface SecurityPanelProps {
  readonly isolateGame: boolean;
  /** Resolves with what to tell the player when the setting did not change. */
  readonly onChangeIsolation: (enabled: boolean) => Promise<string | null>;
  readonly loadIsolationStatus: () => Promise<IsolationStatus>;
}

const LIMITS: readonly string[] = [
  "Se aplica a las versiones descargadas y a los modpacks. El cliente 1.8.9 compilado en local se inicia sin aislar.",
  "No protege la sesión de tu cuenta de Minecraft: el juego la necesita para entrar a los servidores.",
  "No se puede entrar a servidores de tu red local ni de este PC (localhost).",
  "Los mods pueden ver los nombres, no el contenido, de las carpetas que llevan hasta el juego, como tu carpeta de usuario.",
  "El juego puede cambiar todo lo de su propia carpeta, mods incluidos. Si un modpack con mods dudosos ya se ejecutó aislado, no lo inicies después sin aislar.",
  "El cambio se aplica la próxima vez que inicies el juego.",
];

const STATUS_UNKNOWN = "No se pudo comprobar si el aislamiento está preparado en este PC.";

/** The Security tab: running the game isolated from the rest of the PC, and what that does and does not cover. */
export function SecurityPanel({ isolateGame, onChangeIsolation, loadIsolationStatus }: SecurityPanelProps) {
  const [status, setStatus] = useState<IsolationStatus | null>(null);
  const [isChanging, setIsChanging] = useState(false);
  const [problem, setProblem] = useState<string | null>(null);

  useEffect(() => {
    let isCurrent = true;
    loadIsolationStatus().then(
      (loaded) => {
        if (isCurrent) setStatus(loaded);
      },
      () => {
        if (isCurrent) setProblem(STATUS_UNKNOWN);
      },
    );
    return () => {
      isCurrent = false;
    };
  }, [loadIsolationStatus]);

  async function change(enabled: boolean) {
    setIsChanging(true);
    setProblem(null);
    const failure = await onChangeIsolation(enabled);
    // Whatever happened, what Windows now has is read again rather than guessed.
    const refreshed = await loadIsolationStatus().catch(() => null);
    setIsChanging(false);
    setProblem(failure ?? (refreshed === null ? STATUS_UNKNOWN : null));
    if (refreshed !== null) setStatus(refreshed);
  }

  const isUnsupported = status !== null && !status.supported;
  // Turning it off is always possible: it is what an isolation error tells the player to do.
  const canChange = !isChanging && (isolateGame || (status !== null && !isUnsupported));
  const asksForAdmin = status?.needsAdminSetup === true && !isolateGame;
  return (
    <TwoColumns
      main={
        <>
          <section aria-labelledby="security-isolation">
            <GroupHeading id="security-isolation">Aislamiento</GroupHeading>
            <div className="flex items-center gap-4 border-t border-border py-[13px]">
              <div className="min-w-0 flex-1">
                <p id="isolate-game" className="font-medium">
                  Aislar el juego del resto del PC
                </p>
                <p className="mt-0.5 max-w-[60ch] text-sm text-muted-foreground">
                  El juego y sus mods se ejecutan en un contenedor de Windows (AppContainer): no pueden leer tus
                  archivos, los datos del navegador ni las sesiones de otras aplicaciones, ni hacer que algo se
                  inicie con Windows.
                </p>
              </div>
              <Switch
                checked={isolateGame}
                onCheckedChange={(checked) => void change(checked)}
                disabled={!canChange}
                aria-labelledby="isolate-game"
              />
            </div>
            <p className="text-sm text-muted-foreground" role="status">
              {isChanging
                ? asksForAdmin
                  ? "Esperando el permiso de administrador…"
                  : "Guardando…"
                : isUnsupported
                  ? "El aislamiento solo está disponible en Windows."
                  : asksForAdmin
                    ? "Al activarlo, Windows pedirá permiso de administrador una sola vez, para que el juego pueda recorrer las carpetas hasta sus archivos."
                    : null}
            </p>
            {problem === null ? null : (
              <p role="alert" className="mt-2 flex items-start gap-2 text-sm text-warning">
                <TriangleAlert className="mt-0.5 size-4 shrink-0" aria-hidden />
                {problem}
              </p>
            )}
          </section>
          <section aria-labelledby="security-limits">
            <GroupHeading id="security-limits">Lo que hay que saber</GroupHeading>
            <ul>
              {LIMITS.map((limit) => (
                <li key={limit} className="border-t border-border py-[11px] text-sm text-secondary-foreground">
                  {limit}
                </li>
              ))}
            </ul>
          </section>
        </>
      }
      aside={
        <div className="mt-[18px] border-t border-border pt-4">
          <p className="flex items-start gap-2 text-sm text-secondary-foreground" role="status">
            <span
              aria-hidden
              className={cn("mt-[7px] size-2 shrink-0 rounded-full", isolateGame ? "bg-success" : "bg-muted-foreground")}
            />
            {isolateGame ? "El juego se inicia aislado." : "El juego se inicia sin aislar."}
          </p>
          <p className="mt-2 text-xs text-muted-foreground">
            Aislar no hace seguro un mod malicioso: limita lo que puede tocar. Instala mods de fuentes en las que
            confíes.
          </p>
        </div>
      }
    />
  );
}
