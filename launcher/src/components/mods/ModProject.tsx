import { useState } from "react";
import { Loading } from "@/components/Loading";
import { ProjectView, type ProjectPreview, Waiting } from "@/components/project/ProjectView";
import { Select } from "@/components/Select";
import { Button } from "@/components/ui/button";
import type { ModsController } from "@/hooks/use-mods";
import { useProject } from "@/hooks/use-project";
import {
  CHANNEL_LABEL,
  type Destination,
  type ProjectVersion,
  recommendedVersion,
  versionLabel,
  versionsFor,
} from "@/lib/content";
import type { ContentApi } from "@/lib/content-api";
import { type InstalledMod, installedEntry } from "@/lib/mods";
import type { PlayTarget } from "@/lib/targets";
import type { PackSummary } from "@/lib/packs";
import { DestinationSelect } from "./DestinationSelect";

/** The menu's value for "whatever is best", which is what is installed without choosing. */
const RECOMMENDED = "recommended";

export interface DestinationChoice {
  /** The installed modpacks, which are destinations too. */
  readonly packs: readonly PackSummary[];
  readonly destination: Destination;
  readonly onChange: (target: PlayTarget) => void;
}

interface ModProjectProps extends DestinationChoice {
  readonly content: ContentApi;
  readonly projectId: string;
  readonly preview: ProjectPreview | null;
  readonly mods: ModsController;
  /** Installing is not possible right now. */
  readonly isLocked: boolean;
  /** Why, or when what is installed takes effect; said beside the button. */
  readonly lockNote: string | null;
  readonly onBack: () => void;
}

export function ModProject(props: ModProjectProps) {
  const { content, projectId, preview, mods, isLocked, lockNote, onBack, ...choice } = props;
  const data = useProject(content, projectId);
  const { destination } = choice;
  const entry = installedEntry(mods.installed ?? [], projectId);
  return (
    <ProjectView
      projectId={projectId}
      data={data}
      preview={preview}
      onBack={onBack}
      openLink={content.openLink}
      versionsMinecraft={destination.minecraft}
      versionAction={(version) => {
        if (entry !== null && entry.versionId === version.id) {
          return <span className="text-xs text-muted-foreground">Instalada</span>;
        }
        if (!version.minecraft.includes(destination.minecraft)) {
          return <span className="text-xs text-muted-foreground">Otro Minecraft</span>;
        }
        return (
          <Button
            variant="secondary"
            size="sm"
            disabled={isLocked || mods.installed === null || entry !== null}
            onClick={() => mods.install(projectId, version.id)}
          >
            Instalar
          </Button>
        );
      }}
      panel={
        <section aria-labelledby="install-heading">
          <h3
            id="install-heading"
            className="pt-4 pb-2 font-mono text-xs font-medium tracking-[0.08em] text-muted-foreground uppercase"
          >
            Instalar en
          </h3>
          <DestinationSelect
            {...choice}
            value={destination}
            versions={data.versions.value}
            disabled={mods.working !== null}
            layout="column"
          />
          {mods.installed === null ? (
            <Loading label="Leyendo sus mods…" />
          ) : entry !== null ? (
            <Present entry={entry} versions={data.versions.value} />
          ) : (
            <Waiting loaded={data.versions} label="Leyendo las versiones…">
              {(versions) => (
                <Pick
                  // A pick made for one Minecraft means nothing on another.
                  key={destination.minecraft}
                  versions={versions}
                  destination={destination}
                  isAdding={mods.working === projectId}
                  isLocked={isLocked}
                  lockNote={lockNote}
                  onInstall={(versionId) => mods.install(projectId, versionId)}
                />
              )}
            </Waiting>
          )}
        </section>
      }
    />
  );
}

interface PresentProps {
  readonly entry: InstalledMod;
  readonly versions: readonly ProjectVersion[] | null;
}

function Present({ entry, versions }: PresentProps) {
  const version = versions?.find((candidate) => candidate.id === entry.versionId);
  const origin = { base: "Viene incluido en Orbit.", pack: "Viene incluido en el modpack." }[entry.source as string];
  return (
    <>
      <p className="mt-3 text-sm">
        {origin ?? "Ya está instalado."}
        {version !== undefined && <span className="text-muted-foreground"> Versión {versionLabel(version)}.</span>}
      </p>
      {entry.removable && (
        <p className="mt-1 text-xs text-muted-foreground">
          Para poner otra versión, quítalo en Instalados y vuelve a instalarlo.
        </p>
      )}
    </>
  );
}

interface PickProps {
  readonly versions: readonly ProjectVersion[];
  readonly destination: Destination;
  readonly isAdding: boolean;
  readonly isLocked: boolean;
  readonly lockNote: string | null;
  readonly onInstall: (versionId?: string) => void;
}

function Pick({ versions, destination, isAdding, isLocked, lockNote, onInstall }: PickProps) {
  const [picked, setPicked] = useState(RECOMMENDED);
  const recommended = recommendedVersion(versions, destination.minecraft);
  if (recommended === null) {
    return (
      <p className="mt-3 text-sm text-muted-foreground">
        No tiene versión de Fabric para Minecraft {destination.minecraft}. Elige otro destino.
      </p>
    );
  }
  return (
    <>
      <p className="pt-4 pb-2 font-mono text-xs font-medium tracking-[0.08em] text-muted-foreground uppercase">
        Versión
      </p>
      <Select
        label="Versión del mod"
        value={picked}
        className="w-full"
        options={[
          { value: RECOMMENDED, label: "Recomendada", detail: versionLabel(recommended) },
          ...versionsFor(versions, destination.minecraft).map((version) => ({
            value: version.id,
            label: versionLabel(version),
            detail: CHANNEL_LABEL[version.channel],
          })),
        ]}
        onChange={setPicked}
      />
      <Button
        className="mt-3 h-10 w-full"
        disabled={isLocked}
        onClick={() => onInstall(picked === RECOMMENDED ? undefined : picked)}
      >
        {isAdding ? "Instalando…" : "Instalar"}
      </Button>
      {lockNote !== null && <p className="mt-2 text-xs text-foreground">{lockNote}</p>}
      <p className="mt-2 text-xs text-muted-foreground">
        Minecraft {destination.minecraft}. Lo que el mod necesite se instala con él.
      </p>
    </>
  );
}
