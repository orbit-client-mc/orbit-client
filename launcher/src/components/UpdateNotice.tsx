import { ArrowDownToLine, LoaderCircle } from "lucide-react";
import { useState } from "react";
import { Button } from "@/components/ui/button";
import { failureText, type UpdateFailure } from "@/lib/update-api";

interface UpdateNoticeProps {
  readonly version: string;
  /** A game is open: closing the launcher now would take it down. */
  readonly isGameOpen: boolean;
  /** Settles only when the launcher did not close to update. */
  readonly onUpdate: () => Promise<UpdateFailure>;
  /** Opens the release page, to install by hand. */
  readonly onDownload: () => void;
}

type Phase = { readonly kind: "idle" } | { readonly kind: "updating" } | { readonly kind: "failed"; readonly failure: UpdateFailure };

/** A newer launcher is out: one press downloads it, closes this one and opens the new one. */
export function UpdateNotice({ version, isGameOpen, onUpdate, onDownload }: UpdateNoticeProps) {
  const [phase, setPhase] = useState<Phase>({ kind: "idle" });
  const isUpdating = phase.kind === "updating";

  function update() {
    setPhase({ kind: "updating" });
    void onUpdate().then((failure) => setPhase({ kind: "failed", failure }));
  }

  const note = isGameOpen
    ? failureText({ kind: "gameOpen" })
    : phase.kind === "failed"
      ? failureText(phase.failure)
      : null;

  return (
    <div role="status" className="mb-3 flex flex-col gap-2 px-3">
      <div className="flex items-center gap-3">
        <ArrowDownToLine aria-hidden className="size-4 shrink-0" />
        <span className="truncate text-sm font-medium">Nueva versión {version}</span>
      </div>
      <Button variant="secondary" size="sm" className="w-full" disabled={isGameOpen || isUpdating} onClick={update}>
        {isUpdating ? <LoaderCircle aria-hidden className="animate-spin" /> : null}
        {isUpdating ? "Descargando…" : "Actualizar y reiniciar"}
      </Button>
      {note === null ? null : (
        <p className="text-xs text-muted-foreground">
          {note}
          {phase.kind === "failed" && phase.failure.kind === "failed" ? (
            <>
              {" "}
              <button type="button" onClick={onDownload} className="underline underline-offset-2 hover:text-foreground">
                Descargar a mano
              </button>
            </>
          ) : null}
        </p>
      )}
    </div>
  );
}
