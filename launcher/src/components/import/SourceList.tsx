import { RadioGroup, RadioGroupItem } from "@/components/ui/radio-group";
import type { ImportScan, ImportSource } from "@/lib/import-types";
import { LAUNCHER_LABEL } from "@/lib/import-view";
import { SectionHeading } from "./SectionHeading";

interface SourceListProps {
  readonly scan: ImportScan;
  readonly selectedId: string | null;
  readonly disabled: boolean;
  readonly onPick: (id: string) => void;
}

function title(source: ImportSource): string {
  return source.kind === "vanilla" ? "Carpeta .minecraft" : `${LAUNCHER_LABEL[source.kind]} · ${source.name}`;
}

function usedBy(source: ImportSource): string | null {
  if (source.kind !== "vanilla") return null;
  const launchers = [LAUNCHER_LABEL.vanilla, ...source.usedBy.map((kind) => LAUNCHER_LABEL[kind])];
  return `La usan: ${launchers.join(", ")}`;
}

function contents(source: ImportSource): string {
  return [
    source.hasSettings ? "ajustes 1.8" : "sin ajustes 1.8",
    `${source.servers} ${source.servers === 1 ? "servidor" : "servidores"}`,
    `${source.resourcePacks.length} ${source.resourcePacks.length === 1 ? "pack" : "packs"}`,
  ].join(" · ");
}

/** The folders there is something to import from, one flat row each. */
export function SourceList({ scan, selectedId, disabled, onPick }: SourceListProps) {
  return (
    <section aria-labelledby="import-sources">
      <SectionHeading id="import-sources" label="Importar desde" />
      {scan.sources.length === 0 ? (
        <p className="border-t border-border py-[13px] text-sm text-muted-foreground">
          No se ha encontrado ninguna carpeta con ajustes, servidores o resource packs para la 1.8.
        </p>
      ) : (
        <RadioGroup
          value={selectedId ?? ""}
          onValueChange={onPick}
          disabled={disabled}
          aria-labelledby="import-sources"
          // The column may be narrower than a folder path: the track must be allowed to shrink.
          className="grid-cols-[minmax(0,1fr)] gap-0"
        >
          {scan.sources.map((source) => (
            <label key={source.id} className="flex cursor-pointer items-start gap-3 border-t border-border py-[13px]">
              <RadioGroupItem value={source.id} className="mt-1" />
              <span className="min-w-0 flex-1">
                <span className="block font-medium">{title(source)}</span>
                {usedBy(source) === null ? null : (
                  <span className="block text-sm text-muted-foreground">{usedBy(source)}</span>
                )}
                <span className="block text-sm text-secondary-foreground tabular-nums">{contents(source)}</span>
                <span className="block truncate font-mono text-xs text-muted-foreground" title={source.folder}>
                  {source.folder}
                </span>
              </span>
            </label>
          ))}
        </RadioGroup>
      )}
      {scan.withoutFiles.length === 0 ? null : (
        <p className="border-t border-border py-[11px] text-sm text-muted-foreground">
          También detectados, sin nada que se pueda importar a la 1.8:{" "}
          {scan.withoutFiles.map((kind) => LAUNCHER_LABEL[kind]).join(", ")}.
        </p>
      )}
    </section>
  );
}
