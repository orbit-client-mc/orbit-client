import { ChevronsUpDown, Plus, Settings2 } from "lucide-react";
import { Segments } from "@/components/Segments";
import { Select } from "@/components/Select";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuRadioGroup,
  DropdownMenuRadioItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { useGameVersions } from "@/hooks/use-game-versions";
import type { BrowseTab } from "@/lib/content";
import { type PackSummary, playablePacks } from "@/lib/packs";
import {
  type FixedMode,
  fixedChoice,
  isPackTarget,
  MODE_LABEL,
  MODES,
  modeOfTarget,
  modeTarget,
  newestFirst,
  packIdOf,
  packTarget,
  type PlayTarget,
  targetOf,
  versionsOfMode,
} from "@/lib/targets";
import { INCOMPLETE_NOTE } from "@/lib/versions-api";

interface TargetPickerProps {
  readonly target: PlayTarget;
  /** `null` while the installed modpacks are being read. */
  readonly packs: readonly PackSummary[] | null;
  /** A game is starting or running: what to play cannot change under it. */
  readonly disabled: boolean;
  readonly onChange: (target: PlayTarget) => void;
  readonly onOpenPacks: (tab: BrowseTab) => void;
}

/**
 * What to play, above Play: first a mode, then one of the versions that mode has. A modpack is
 * picked instead of a version, since it brings its own.
 */
export function TargetPicker({ target, packs, disabled, onChange, onOpenPacks }: TargetPickerProps) {
  const mode = modeOfTarget(target);
  const { versions } = useGameVersions();
  const chosenPack = packs?.find((pack) => pack.id === packIdOf(target)) ?? null;
  const playable = playablePacks(packs ?? []);

  /** Picking "Modpack" plays the first one; with none to play, it opens where they are managed. */
  function pickModpack() {
    if (playable.length > 0) onChange(packTarget(playable[0].id));
    else onOpenPacks((packs?.length ?? 0) > 0 ? "installed" : "search");
  }

  return (
    <div className="flex flex-col items-center gap-2">
      <Segments
        label="Modo"
        value={mode}
        disabled={disabled}
        options={MODES.map((option) => ({
          value: option,
          label: MODE_LABEL[option],
          onSelect:
            option === "modpack"
              ? pickModpack
              : () => onChange(modeTarget(target, chosenPack?.minecraft ?? null, option, versions)),
        }))}
      />
      {isPackTarget(target) ? (
        <PackSelector
          target={target}
          packs={packs}
          disabled={disabled}
          onChange={onChange}
          onOpenPacks={onOpenPacks}
        />
      ) : (
        <VersionRow mode={fixedChoice(target).mode} target={target} disabled={disabled} onChange={onChange} />
      )}
    </div>
  );
}

interface VersionRowProps extends Pick<TargetPickerProps, "target" | "disabled" | "onChange"> {
  readonly mode: FixedMode;
}

/** Orbit has so few versions that they sit side by side; the others have dozens, in a menu. */
function VersionRow({ mode, target, disabled, onChange }: VersionRowProps) {
  const { versions, isComplete } = useGameVersions();
  if (isPackTarget(target)) return null;
  const current = fixedChoice(target).version;
  const pick = (version: string) => {
    const next = targetOf(version, mode);
    if (next !== null) onChange(next);
  };
  if (mode === "orbit") {
    return (
      <Segments
        label="Versión de Minecraft"
        value={current}
        disabled={disabled}
        options={versionsOfMode(mode, versions).map((version) => ({
          value: version,
          label: version,
          onSelect: () => pick(version),
        }))}
      />
    );
  }
  return (
    <Select
      label="Versión de Minecraft"
      value={current}
      disabled={disabled}
      // The one being played is there also while the list does not have it.
      options={newestFirst([...versionsOfMode(mode, versions), current]).map((version) => ({
        value: version,
        label: version,
      }))}
      note={isComplete ? undefined : INCOMPLETE_NOTE}
      onChange={pick}
      align="center"
      // The height of the buttons it takes the place of, so nothing below it moves.
      className="h-9.5 w-80"
    />
  );
}

type PackSelectorProps = Pick<TargetPickerProps, "target" | "packs" | "disabled" | "onChange" | "onOpenPacks">;

function PackSelector({ target, packs, disabled, onChange, onOpenPacks }: PackSelectorProps) {
  const chosen = packs?.find((pack) => pack.id === packIdOf(target)) ?? null;
  const label =
    packs === null
      ? "Leyendo tus modpacks…"
      : chosen?.problem === null
        ? `${chosen.name} · ${chosen.minecraft}`
        : "Modpack no disponible";
  return (
    <DropdownMenu>
      <DropdownMenuTrigger
        disabled={disabled}
        aria-label={`Modpack: ${label}. Cambiar de modpack`}
        // The height of the version row it takes the place of, so nothing below it moves.
        className="flex h-9.5 w-80 items-center gap-2 rounded-lg border border-border px-3 text-sm transition-colors outline-none hover:bg-muted/60 focus-visible:ring-2 focus-visible:ring-ring/60 disabled:cursor-not-allowed disabled:opacity-40"
      >
        <span className="min-w-0 flex-1 truncate">{label}</span>
        <ChevronsUpDown className="size-4 shrink-0 text-muted-foreground" aria-hidden />
      </DropdownMenuTrigger>
      <DropdownMenuContent align="center">
        <DropdownMenuRadioGroup value={target} onValueChange={(next) => onChange(next as PlayTarget)}>
          {playablePacks(packs ?? []).map((pack) => (
            <DropdownMenuRadioItem key={pack.id} value={packTarget(pack.id)}>
              <span className="truncate">{pack.name}</span>
              <span className="ml-auto pl-2 text-xs text-muted-foreground">{pack.minecraft}</span>
            </DropdownMenuRadioItem>
          ))}
        </DropdownMenuRadioGroup>
        <DropdownMenuSeparator />
        <DropdownMenuItem onSelect={() => onOpenPacks("search")}>
          <Plus aria-hidden />
          Añadir modpack…
        </DropdownMenuItem>
        <DropdownMenuItem onSelect={() => onOpenPacks("installed")}>
          <Settings2 aria-hidden />
          Gestionar modpacks…
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  );
}
