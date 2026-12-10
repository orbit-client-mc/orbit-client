import { CircleAlert, TriangleAlert, X } from "lucide-react";
import { Fragment, useState } from "react";
import { Button } from "@/components/ui/button";
import { OrbitSpinner } from "@/components/OrbitSpinner";
import type { GameNotice } from "@/lib/readiness-summary";
import { cn } from "@/lib/utils";

interface LaunchNoticeProps {
  readonly notice: GameNotice;
  readonly onDismiss: () => void;
  readonly onViewLogs: () => void;
  /** Resolves with what to tell the player when isolation could not be prepared. */
  readonly onPrepareIsolation: () => Promise<string | null>;
}

/** One flat row above the tabs: what happened, what to do, and the technical text small underneath. */
export function LaunchNotice({ notice, onDismiss, onViewLogs, onPrepareIsolation }: LaunchNoticeProps) {
  const isError = notice.severity === "error";
  const Icon = isError ? CircleAlert : TriangleAlert;
  return (
    <div
      role={isError ? "alert" : "status"}
      className="mt-4 flex items-start gap-3 border-y border-border py-3"
    >
      <Icon aria-hidden className={cn("mt-0.5 size-4 shrink-0", isError ? "text-destructive" : "text-warning")} />
      <div className="min-w-0 flex-1 text-sm">
        <p>{notice.message}</p>
        {notice.next !== undefined ? <p className="mt-0.5 text-muted-foreground">{notice.next}</p> : null}
        {notice.more !== undefined ? (
          <p className="mt-0.5 text-muted-foreground">
            {notice.more === 1 ? "Hay otro problema más." : `Hay otros ${notice.more} problemas más.`}
          </p>
        ) : null}
        {notice.detail !== undefined ? (
          <p className="mt-1 font-mono text-xs break-words text-muted-foreground">
            <BreakableAtSeparators text={notice.detail} />
          </p>
        ) : null}
        {notice.action === "prepareIsolation" ? <PrepareIsolation onPrepare={onPrepareIsolation} /> : null}
      </div>
      {notice.action === "viewLogs" ? (
        <Button variant="outline" size="sm" onClick={onViewLogs}>
          Ver registros
        </Button>
      ) : null}
      {notice.dismissible ? (
        <Button variant="ghost" size="icon-sm" aria-label="Cerrar aviso" onClick={onDismiss}>
          <X />
        </Button>
      ) : null}
    </div>
  );
}

function PrepareIsolation({ onPrepare }: { readonly onPrepare: () => Promise<string | null> }) {
  const [isPreparing, setPreparing] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);

  function prepare() {
    setPreparing(true);
    setFailure(null);
    void onPrepare().then((reason) => {
      setPreparing(false);
      setFailure(reason);
    });
  }

  return (
    <div className="mt-2 flex flex-wrap items-center gap-3">
      <Button variant="outline" size="sm" disabled={isPreparing} onClick={prepare}>
        {isPreparing ? <OrbitSpinner /> : null}
        {isPreparing ? "Preparando…" : "Preparar aislamiento"}
      </Button>
      {failure === null ? null : <p className="text-muted-foreground">{failure}</p>}
    </div>
  );
}

/** A long path wraps after a folder separator instead of in the middle of a name. */
function BreakableAtSeparators({ text }: { readonly text: string }) {
  return text.split(/(?<=[\\/])/).map((part, index) => (
    // The parts are a fixed split of one string, so their position is their identity.
    <Fragment key={index}>
      {part}
      <wbr />
    </Fragment>
  ));
}
