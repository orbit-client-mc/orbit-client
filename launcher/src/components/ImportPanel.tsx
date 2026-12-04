import { useEffect } from "react";
import { Button } from "@/components/ui/button";
import type { ImportController } from "@/hooks/use-import";
import type { GamePhase } from "@/lib/game-state";
import { hasSelection, type ImportState, selectedSource } from "@/lib/import-state";
import { describeImportError, formatBytes, reportLines } from "@/lib/import-view";
import { SectionHeading } from "./import/SectionHeading";
import { SelectionList } from "./import/SelectionList";
import { SourceList } from "./import/SourceList";
import { TwoColumns } from "./TwoColumns";

interface ImportPanelProps {
  readonly importer: ImportController;
  readonly phase: GamePhase;
}

/** Brings controls, settings, servers and resource packs from another launcher into the game folder. */
export function ImportPanel({ importer, phase }: ImportPanelProps) {
  const { state, scan, dispatch, run } = importer;
  const source = selectedSource(state);

  // Each visit looks again: a launcher or a pack may have appeared since the last one.
  useEffect(() => {
    scan();
  }, [scan]);

  return (
    <TwoColumns
      main={
        state.scan === null ? (
          <ScanStatus state={state} />
        ) : (
          <>
            <SourceList
              scan={state.scan}
              selectedId={state.sourceId}
              disabled={state.running}
              onPick={(id) => dispatch({ type: "sourcePicked", id })}
            />
            {source === null ? null : (
              <SelectionList source={source} selection={state.selection} disabled={state.running} dispatch={dispatch} />
            )}
          </>
        )
      }
      aside={<ImportSummary state={state} phase={phase} onRun={run} onScan={scan} />}
    />
  );
}

function ScanStatus({ state }: { readonly state: ImportState }) {
  if (state.scanError === null) {
    return <p className="py-10 text-sm text-muted-foreground">Buscando otros launchers…</p>;
  }
  const { message, detail } = describeImportError(state.scanError);
  return (
    <div className="py-10 text-sm" role="alert">
      <p className="text-destructive">{message}</p>
      {detail === undefined ? null : <p className="mt-1 font-mono text-xs text-muted-foreground">{detail}</p>}
    </div>
  );
}

interface ImportSummaryProps {
  readonly state: ImportState;
  readonly phase: GamePhase;
  readonly onRun: () => void;
  readonly onScan: () => void;
}

function ImportSummary({ state, phase, onRun, onScan }: ImportSummaryProps) {
  const chosen = new Set(state.selection.resourcePacks);
  const bytes = (selectedSource(state)?.resourcePacks ?? [])
    .filter((pack) => chosen.has(pack.name))
    .reduce((total, pack) => total + pack.bytes, 0);
  const isGameOpen = phase !== "idle";
  return (
    <aside aria-label="Resumen de la importación">
      <SectionHeading id="import-summary" label="Importación" />
      <p className="border-t border-border py-[11px] text-sm text-muted-foreground">
        El otro launcher solo se lee. Antes de cambiar tus ajustes o tu lista de servidores se guarda una copia.
        Los resource packs que ya tienes no se sobrescriben.
      </p>
      {bytes === 0 ? null : (
        <p className="border-t border-border py-[11px] text-sm">Se copiarán {formatBytes(bytes)} de resource packs.</p>
      )}
      <div className="flex flex-col gap-2 border-t border-border pt-[14px]">
        <Button size="lg" disabled={isGameOpen || state.running || !hasSelection(state.selection)} onClick={onRun}>
          {state.running ? "Importando…" : "Importar selección"}
        </Button>
        <Button variant="ghost" disabled={state.scanning || state.running} onClick={onScan}>
          {state.scanning ? "Buscando…" : "Volver a buscar"}
        </Button>
        {isGameOpen ? (
          <p className="text-sm text-warning">Cierra el juego para importar: al salir sobrescribe sus ajustes.</p>
        ) : null}
      </div>
      <ImportOutcome state={state} />
    </aside>
  );
}

function ImportOutcome({ state }: { readonly state: ImportState }) {
  if (state.error !== null) {
    const { message, detail } = describeImportError(state.error);
    return (
      <div className="mt-[18px] text-sm" role="alert">
        <p className="text-destructive">{message}</p>
        {detail === undefined ? null : (
          <p className="mt-1 font-mono text-xs break-words text-muted-foreground">{detail}</p>
        )}
      </div>
    );
  }
  if (state.report === null) return null;
  return (
    <div className="mt-[18px] text-sm" role="status">
      {reportLines(state.report).map((line) => (
        <p key={line}>{line}</p>
      ))}
      {state.report.backupDir === null ? null : (
        <p className="mt-2 font-mono text-xs break-all text-muted-foreground">Copia anterior: {state.report.backupDir}</p>
      )}
    </div>
  );
}
