import type { ReactNode } from "react";
import type { GameFailure, Readiness } from "@/lib/game-types";
import { GC_SHORT_LABEL } from "@/lib/jvm";
import { type SummaryTone, summarizeReadiness } from "@/lib/readiness-summary";
import type { JvmSettings } from "@/lib/types";
import { cn } from "@/lib/utils";

const TONE_DOT: Readonly<Record<SummaryTone, string>> = {
  checking: "bg-input",
  ok: "bg-success",
  warning: "bg-warning",
  error: "bg-destructive",
};

interface ClientStatusProps {
  readonly jvm: JvmSettings;
  readonly readiness: Readiness | null;
  readonly readinessError: GameFailure | null;
  readonly onOpenJavaSettings: () => void;
  /** Sits at the end of the status line. */
  readonly action: ReactNode;
}

/** What a launch would find right now: a status line and the facts under it. */
export function ClientStatus({ jvm, readiness, readinessError, onOpenJavaSettings, action }: ClientStatusProps) {
  const local = summarizeReadiness(readiness, readinessError, Math.floor(Date.now() / 1000));
  return (
    <section aria-label="Estado del cliente" className="shrink-0 border-t border-border">
      <div className="flex items-center gap-3 py-2.5">
        <p className="flex items-center gap-2 text-sm text-secondary-foreground" role="status">
          <span aria-hidden className={cn("size-2 shrink-0 rounded-full", TONE_DOT[local.tone])} />
          {local.label}
        </p>
        <div className="ml-auto">{action}</div>
      </div>
      <dl className="grid grid-cols-[minmax(0,1fr)_minmax(0,1.4fr)_minmax(0,0.8fr)_minmax(0,1fr)] gap-x-6 border-t border-border py-4">
        <Fact term="Java" value={local.java} />
        <Fact term={local.clientTerm} value={local.client} />
        <Fact term={local.builtTerm} value={local.builtAgo ?? "—"} />
        <Fact term="Memoria" value={`${jvm.memoryGb} GB · ${GC_SHORT_LABEL[jvm.gc]}`}>
          <button
            type="button"
            onClick={onOpenJavaSettings}
            className="rounded-sm text-xs text-muted-foreground underline underline-offset-4 transition-colors hover:text-foreground focus-visible:ring-2 focus-visible:ring-ring/60 focus-visible:outline-none"
          >
            Cambiar
          </button>
        </Fact>
      </dl>
    </section>
  );
}

interface FactProps {
  readonly term: string;
  readonly value: string;
  readonly children?: ReactNode;
}

function Fact({ term, value, children }: FactProps) {
  return (
    <div className="min-w-0">
      <dt className="font-mono text-xs font-medium tracking-[0.08em] text-muted-foreground uppercase">{term}</dt>
      <dd className="mt-1 flex items-baseline gap-2 text-sm font-medium">
        <span className="truncate" title={value}>
          {value}
        </span>
        {children}
      </dd>
    </div>
  );
}
