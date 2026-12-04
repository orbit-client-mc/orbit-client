import { type ReactNode, useState } from "react";
import { Segments } from "@/components/Segments";
import { Select } from "@/components/Select";
import {
  CHANNEL_LABEL,
  type Channel,
  describeDate,
  minecraftsOf,
  type ProjectVersion,
  versionLabel,
  versionsFor,
} from "@/lib/content";
import { describeDownloads } from "@/lib/mods";
import { newestFirst } from "@/lib/targets";
import { cn } from "@/lib/utils";

const EVERY = "all";
const CHANNEL_TONE: Readonly<Record<Channel, string>> = {
  release: "text-success",
  beta: "text-warning",
  alpha: "text-destructive",
};

interface VersionListProps {
  readonly versions: readonly ProjectVersion[];
  /** The Minecraft the list starts filtered to; `null` shows every version. */
  readonly initialMinecraft: string | null;
  /** What goes at the end of a row. */
  readonly action: (version: ProjectVersion) => ReactNode;
}

/** Every version of a project, to compare them and install any. */
export function VersionList({ versions, initialMinecraft, action }: VersionListProps) {
  const [minecraft, setMinecraft] = useState(initialMinecraft ?? EVERY);
  const [onlyStable, setOnlyStable] = useState(false);
  const shown = versionsFor(versions, minecraft === EVERY ? null : minecraft).filter(
    (version) => !onlyStable || version.channel === "release",
  );
  // Only the ones the project has, and the one the list started on even if it has no file.
  const filters = newestFirst([...minecraftsOf(versions), ...(initialMinecraft === null ? [] : [initialMinecraft])]);
  return (
    <>
      <div className="flex flex-wrap items-center gap-2 py-3">
        <Select
          label="Minecraft"
          value={minecraft}
          options={[
            { value: EVERY, label: "Todo Minecraft" },
            ...filters.map((value) => ({ value, label: `Minecraft ${value}` })),
          ]}
          onChange={setMinecraft}
          className="w-48"
        />
        <Segments
          label="Canal"
          value={onlyStable ? "stable" : "any"}
          disabled={false}
          options={[
            { value: "any", label: "Con betas", onSelect: () => setOnlyStable(false) },
            { value: "stable", label: "Solo estables", onSelect: () => setOnlyStable(true) },
          ]}
        />
      </div>
      {shown.length === 0 ? (
        <p className="py-4 text-sm text-muted-foreground">No hay versiones con ese filtro.</p>
      ) : (
        <ul className="divide-y divide-border border-t border-border">
          {shown.map((version) => (
            <li key={version.id} className="flex items-center gap-3 py-2.5">
              <span className={cn("w-12 shrink-0 font-mono text-xs", CHANNEL_TONE[version.channel])}>
                {CHANNEL_LABEL[version.channel]}
              </span>
              <div className="min-w-0 flex-1">
                <p className="truncate text-sm font-medium select-text" title={versionLabel(version)}>
                  {versionLabel(version)}
                </p>
                <p className="truncate text-xs text-muted-foreground">
                  Minecraft {version.minecraft.join(", ")}
                  {describeDate(version.published) && ` · ${describeDate(version.published)}`}
                  {` · ${describeDownloads(version.downloads)}`}
                </p>
              </div>
              <div className="flex shrink-0 justify-end">{action(version)}</div>
            </li>
          ))}
        </ul>
      )}
    </>
  );
}
