import { Button } from "@/components/ui/button";
import { type ImportAction, newPackNames } from "@/lib/import-state";
import type { ImportSelection, ImportSource } from "@/lib/import-types";
import { displayPackName, formatBytes } from "@/lib/import-view";
import { ChoiceRow } from "./ChoiceRow";
import { SectionHeading } from "./SectionHeading";

interface SelectionListProps {
  readonly source: ImportSource;
  readonly selection: ImportSelection;
  readonly disabled: boolean;
  readonly dispatch: (action: ImportAction) => void;
}

const NO_SETTINGS = "Sus ajustes no están en el formato de la 1.8.";

/** What to take from the picked source: nothing is selected until the player says so. */
export function SelectionList({ source, selection, disabled, dispatch }: SelectionListProps) {
  const change = (next: Partial<ImportSelection>) => dispatch({ type: "selectionChanged", change: next });
  const noSettings = disabled || !source.hasSettings;
  return (
    <>
      <section aria-labelledby="import-what">
        <SectionHeading id="import-what" label="Qué importar" />
        <ul>
          <ChoiceRow
            title="Controles"
            description={source.hasSettings ? "Teclas, sensibilidad y ratón." : NO_SETTINGS}
            checked={selection.controls}
            disabled={noSettings}
            onChange={(controls) => change({ controls })}
          />
          <ChoiceRow
            title="Ajustes del juego"
            description={source.hasSettings ? "Vídeo, sonido, chat e idioma." : NO_SETTINGS}
            checked={selection.options}
            disabled={noSettings}
            onChange={(options) => change({ options })}
          />
          <ChoiceRow
            title="Servidores"
            description={
              source.servers === 0
                ? "No hay lista de servidores."
                : `${source.servers} en el origen. Se añaden los que no tengas; los tuyos se quedan.`
            }
            checked={selection.servers}
            disabled={disabled || source.servers === 0}
            onChange={(servers) => change({ servers })}
          />
        </ul>
      </section>
      <PackList source={source} selection={selection} disabled={disabled} dispatch={dispatch} />
    </>
  );
}

function PackList({ source, selection, disabled, dispatch }: SelectionListProps) {
  if (source.resourcePacks.length === 0) return null;
  const available = newPackNames(source).length;
  const chosen = new Set(selection.resourcePacks);
  const toggleAll = (on: boolean) => dispatch({ type: "allPacksToggled", on });
  return (
    <section aria-labelledby="import-packs">
      <SectionHeading
        id="import-packs"
        label={`Resource packs · ${chosen.size} de ${available} elegidos`}
        actions={
          <span className="flex gap-1">
            <Button variant="ghost" size="sm" disabled={disabled || available === 0} onClick={() => toggleAll(true)}>
              Todos
            </Button>
            <Button variant="ghost" size="sm" disabled={disabled || chosen.size === 0} onClick={() => toggleAll(false)}>
              Ninguno
            </Button>
          </span>
        }
      />
      <ul>
        {source.resourcePacks.map((pack) => (
          <ChoiceRow
            key={pack.name}
            title={displayPackName(pack.name)}
            description={pack.installed ? `${formatBytes(pack.bytes)} · ya lo tienes` : formatBytes(pack.bytes)}
            checked={chosen.has(pack.name)}
            disabled={disabled || pack.installed}
            onChange={(on) => dispatch({ type: "packToggled", name: pack.name, on })}
          />
        ))}
      </ul>
    </section>
  );
}
