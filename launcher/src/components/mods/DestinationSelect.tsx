import { Segments } from "@/components/Segments";
import { Select } from "@/components/Select";
import { useGameVersions } from "@/hooks/use-game-versions";
import {
  type Destination,
  DESTINATION_TYPES,
  destinationsOfType,
  destinationType,
  playsOn,
  type ProjectVersion,
  switchDestination,
} from "@/lib/content";
import type { PackSummary } from "@/lib/packs";
import { MODE_LABEL, type PlayTarget } from "@/lib/targets";
import { INCOMPLETE_NOTE } from "@/lib/versions-api";
import { cn } from "@/lib/utils";

interface DestinationSelectProps {
  readonly packs: readonly PackSummary[];
  readonly value: Destination;
  readonly disabled: boolean;
  /** To show where a project cannot go; `null` while they are unknown, or with no project open. */
  readonly versions: readonly ProjectVersion[] | null;
  readonly onChange: (target: PlayTarget) => void;
  /** Side by side in a header, or one above the other in a narrow panel. */
  readonly layout: "row" | "column";
}

/** Where a mod is added: first the type, then the version, or which modpack. */
export function DestinationSelect({ packs, value, disabled, versions, onChange, layout }: DestinationSelectProps) {
  const { versions: gameVersions, isComplete } = useGameVersions();
  const type = destinationType(value);
  const listed = destinationsOfType(type, gameVersions, packs);
  // The one chosen is offered also while the list does not have it.
  const options = listed.some((option) => option.target === value.target) ? listed : [value, ...listed];
  const isPack = type === "modpack";
  return (
    <div className={cn("flex min-w-0 gap-2", layout === "column" ? "flex-col" : "items-center")}>
      <div className={cn(layout === "row" && "w-60 shrink-0")}>
        <Segments
          label="Tipo de destino"
          value={type}
          disabled={disabled}
          fill
          options={DESTINATION_TYPES.map((option) => {
            const next = switchDestination(option, value, gameVersions, packs);
            return {
              value: option,
              label: MODE_LABEL[option],
              onSelect: next === null ? null : () => onChange(next.target),
              unavailable: "No tienes modpacks instalados",
            };
          })}
        />
      </div>
      <Select
        label={isPack ? "Modpack" : "Versión de Minecraft"}
        value={value.target}
        disabled={disabled}
        options={options.map((option) => {
          const fits = versions === null || playsOn(versions, option.minecraft);
          const own = isPack ? option.minecraft : undefined;
          return {
            value: option.target,
            label: isPack ? option.label : option.minecraft,
            detail: fits ? own : "sin versión",
          };
        })}
        note={type === "fabric" && !isComplete ? INCOMPLETE_NOTE : undefined}
        onChange={(next) => onChange(next as PlayTarget)}
        align="end"
        className={layout === "column" ? "w-full" : "w-44 shrink-0"}
      />
    </div>
  );
}
