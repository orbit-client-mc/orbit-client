import { ArrowDown, Check, Copy } from "lucide-react";
import { memo, useLayoutEffect, useRef, useState } from "react";
import { Button } from "@/components/ui/button";
import { useCopy } from "@/hooks/use-copy";
import type { GamePhase } from "@/lib/game-state";
import type { LogLevel, LogLine } from "@/lib/game-types";
import { latestLogPath } from "@/lib/readiness-summary";
import { cn } from "@/lib/utils";

/** Within this many pixels of the end counts as "following the output". */
const FOLLOW_THRESHOLD_PX = 24;
const TAB_SIZE = 4;

const LEVEL_CLASS: Readonly<Record<LogLevel, string>> = {
  debug: "text-muted-foreground",
  info: "text-secondary-foreground",
  warn: "text-warning",
  error: "text-destructive",
};

interface LogsPanelProps {
  readonly lines: readonly LogLine[];
  readonly phase: GamePhase;
  /** The game's folder, to say where it also keeps its own copy of the output. */
  readonly instanceDir: string | null;
}

export function LogsPanel({ lines, phase, instanceDir }: LogsPanelProps) {
  if (lines.length === 0) return <EmptyLogs phase={phase} />;
  return <LogView lines={lines} instanceDir={instanceDir} />;
}

function EmptyLogs({ phase }: { readonly phase: GamePhase }) {
  const { title, body } = EMPTY_COPY[phase];
  return (
    <div className="max-w-[460px] pt-10">
      <p className="font-medium">{title}</p>
      <p className="mt-1 text-sm text-muted-foreground">{body}</p>
    </div>
  );
}

const EMPTY_COPY: Readonly<Record<GamePhase, { title: string; body: string }>> = {
  idle: {
    title: "Todavía no hay registros",
    body: "Cuando inicies el juego, su salida aparecerá aquí en directo y quedará guardada para revisarla después.",
  },
  starting: {
    title: "Iniciando el juego…",
    body: "La salida aparecerá aquí en cuanto Java empiece a escribir.",
  },
  running: {
    title: "El juego aún no ha escrito nada",
    body: "Su salida aparecerá aquí en directo.",
  },
};

function LogView({ lines, instanceDir }: { readonly lines: readonly LogLine[]; readonly instanceDir: string | null }) {
  const scroller = useRef<HTMLDivElement>(null);
  const [following, setFollowing] = useState(true);
  const { copied, copy } = useCopy();

  // Follow the output while the player is at the end; leave the view alone once they scroll up to read.
  useLayoutEffect(() => {
    const element = scroller.current;
    if (element !== null && following) element.scrollTop = element.scrollHeight;
  }, [lines, following]);

  function onScroll() {
    const element = scroller.current;
    if (element === null) return;
    setFollowing(element.scrollHeight - element.scrollTop - element.clientHeight < FOLLOW_THRESHOLD_PX);
  }

  function goToEnd() {
    setFollowing(true);
    const element = scroller.current;
    if (element !== null) element.scrollTop = element.scrollHeight;
  }

  return (
    <div className="flex h-full min-h-0 flex-col">
      <div className="flex items-center gap-3 pb-2">
        <p className="font-mono text-xs text-muted-foreground tabular-nums">
          {lines.length} {lines.length === 1 ? "línea" : "líneas"}
        </p>
        <Button
          variant="ghost"
          size="sm"
          className="ml-auto"
          onClick={() => void copy(lines.map((line) => line.text).join("\n"))}
        >
          {copied ? <Check /> : <Copy />}
          {copied ? "Copiado" : "Copiar registro"}
        </Button>
      </div>
      <div className="relative min-h-0 flex-1">
        <div
          ref={scroller}
          onScroll={onScroll}
          role="log"
          aria-label="Registros del juego"
          aria-live="off"
          tabIndex={0}
          style={{ tabSize: TAB_SIZE }}
          className="h-full overflow-y-auto border-y border-border py-2 font-mono text-xs leading-5 outline-none focus-visible:ring-2 focus-visible:ring-ring/50"
        >
          {lines.map((line) => (
            <LogRow key={line.seq} line={line} />
          ))}
        </div>
        {following ? null : (
          <Button variant="secondary" size="sm" className="absolute right-3 bottom-3" onClick={goToEnd}>
            <ArrowDown />
            Ir al final
          </Button>
        )}
      </div>
      {instanceDir !== null ? (
        <p className="truncate pt-2 font-mono text-xs text-muted-foreground" title={latestLogPath(instanceDir)}>
          El juego también guarda su salida en {latestLogPath(instanceDir)}
        </p>
      ) : null}
    </div>
  );
}

/** Memoized: a batch of new lines renders only the new rows, not the thousands above them. */
const LogRow = memo(function LogRow({ line }: { readonly line: LogLine }) {
  return (
    <div className={cn("px-1 break-words whitespace-pre-wrap", LEVEL_CLASS[line.level])}>
      {line.text === "" ? " " : line.text}
    </div>
  );
});
