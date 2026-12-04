import { useState } from "react";
import { ProjectView, type ProjectPreview, Waiting } from "@/components/project/ProjectView";
import { Select } from "@/components/Select";
import { Button } from "@/components/ui/button";
import type { PacksController } from "@/hooks/use-packs";
import { useProject } from "@/hooks/use-project";
import {
  CHANNEL_LABEL,
  minecraftsOf,
  type ProjectVersion,
  recommendedVersion,
  versionLabel,
  versionsFor,
} from "@/lib/content";
import type { ContentApi } from "@/lib/content-api";
import { describePackProblem, type PackSummary } from "@/lib/packs";
import { newestFirst, packIdOf, packTarget, type PlayTarget } from "@/lib/targets";

const RECOMMENDED = "recommended";

/** What a modpack's page and the installed list can do with a pack. */
export interface PackActions {
  readonly controller: PacksController;
  /** What Play launches. */
  readonly playTarget: PlayTarget;
  /** A game is starting or running: what to play cannot change, and nothing can be removed. */
  readonly isGameBusy: boolean;
  readonly onChoose: (target: PlayTarget) => void;
  readonly onInstall: (projectId: string, title: string, minecraft: string, versionId?: string) => void;
  readonly onRemove: (pack: PackSummary) => void;
}

interface PackProjectProps extends PackActions {
  readonly content: ContentApi;
  readonly projectId: string;
  readonly preview: ProjectPreview | null;
  /** The Minecraft the search was filtered to. */
  readonly preferred: string;
  readonly onBack: () => void;
}

export function PackProject({ content, projectId, preview, preferred, onBack, ...actions }: PackProjectProps) {
  const data = useProject(content, projectId);
  const [picked, setPicked] = useState<string | null>(null);
  // The one picked, or else the one searched for, or else the pack's newest.
  const playable = minecraftsOf(data.versions.value ?? []);
  const minecraft = [picked, preferred, ...playable].find(
    (candidate): candidate is string => candidate !== null && playable.includes(candidate),
  );
  const { controller, onInstall } = actions;
  const installed = controller.packs?.find((pack) => pack.id === projectId) ?? null;
  const title = data.page.value?.title ?? preview?.title ?? projectId;
  const canInstall = installed === null && controller.packs !== null && controller.installing === null;

  return (
    <ProjectView
      projectId={projectId}
      data={data}
      preview={preview}
      onBack={onBack}
      openLink={content.openLink}
      versionsMinecraft={minecraft ?? null}
      versionAction={(version) => {
        if (installed?.versionNumber === version.number && version.minecraft.includes(installed.minecraft ?? "")) {
          return <span className="text-xs text-muted-foreground">Instalada</span>;
        }
        // A version for both goes to the one picked beside the list.
        const target =
          minecraft !== undefined && version.minecraft.includes(minecraft)
            ? minecraft
            : newestFirst(version.minecraft)[0];
        return (
          <Button
            variant="secondary"
            size="sm"
            disabled={!canInstall}
            onClick={() => onInstall(projectId, title, target, version.id)}
          >
            Instalar
          </Button>
        );
      }}
      panel={
        <section aria-labelledby="pack-heading">
          <h3
            id="pack-heading"
            className="pt-4 pb-2 font-mono text-xs font-medium tracking-[0.08em] text-muted-foreground uppercase"
          >
            {installed === null ? "Instalar" : "Instalado"}
          </h3>
          {installed !== null ? (
            <InstalledPanel pack={installed} {...actions} />
          ) : (
            <Waiting loaded={data.versions} label="Leyendo las versiones…">
              {(loaded) =>
                minecraft === undefined ? (
                  <p className="text-sm text-muted-foreground">
                    No tiene versiones de Fabric para un Minecraft que el launcher pueda jugar (1.14 o posterior).
                  </p>
                ) : (
                  <>
                    <Select
                      label="Versión de Minecraft"
                      value={minecraft}
                      options={playable.map((candidate) => ({ value: candidate, label: `Minecraft ${candidate}` }))}
                      onChange={setPicked}
                      className="w-full"
                    />
                    <Pick
                      key={minecraft}
                      versions={loaded}
                      minecraft={minecraft}
                      isAdding={controller.installing?.projectId === projectId}
                      isLocked={!canInstall}
                      onInstall={(versionId) => onInstall(projectId, title, minecraft, versionId)}
                    />
                  </>
                )
              }
            </Waiting>
          )}
        </section>
      }
    />
  );
}

function InstalledPanel({
  pack,
  playTarget,
  isGameBusy,
  onChoose,
  onRemove,
}: PackActions & { readonly pack: PackSummary }) {
  const isChosen = packIdOf(playTarget) === pack.id;
  // A newer launcher may keep the player's things where this one does not know to look.
  const isNewer = pack.problem === "newerSchema";
  return (
    <>
      <p className="text-sm">
        {pack.problem === null
          ? `Versión ${pack.versionNumber} para Minecraft ${pack.minecraft}.`
          : describePackProblem(pack.problem)}
      </p>
      {pack.problem === null && (
        <Button
          className="mt-3 h-10 w-full"
          disabled={isChosen || isGameBusy}
          onClick={() => onChoose(packTarget(pack.id))}
        >
          {isChosen ? "Es el que se juega" : "Elegir para jugar"}
        </Button>
      )}
      <Button variant="outline" className="mt-2 w-full" disabled={isGameBusy || isNewer} onClick={() => onRemove(pack)}>
        Quitar…
      </Button>
      <p className="mt-2 text-xs text-muted-foreground">
        {isNewer
          ? "Actualiza el launcher para quitarlo."
          : "Para poner otra versión, quítalo y vuelve a instalarlo. Tus mundos y capturas se guardan aparte: tendrás que copiarlos de vuelta."}
      </p>
    </>
  );
}

interface PickProps {
  readonly versions: readonly ProjectVersion[];
  readonly minecraft: string;
  readonly isAdding: boolean;
  readonly isLocked: boolean;
  readonly onInstall: (versionId?: string) => void;
}

function Pick({ versions, minecraft, isAdding, isLocked, onInstall }: PickProps) {
  const [picked, setPicked] = useState(RECOMMENDED);
  const recommended = recommendedVersion(versions, minecraft);
  if (recommended === null) return null;
  return (
    <>
      <p className="pt-4 pb-2 font-mono text-xs font-medium tracking-[0.08em] text-muted-foreground uppercase">
        Versión del modpack
      </p>
      <Select
        label="Versión del modpack"
        value={picked}
        className="w-full"
        options={[
          { value: RECOMMENDED, label: "Recomendada", detail: versionLabel(recommended) },
          ...versionsFor(versions, minecraft).map((version) => ({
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
      <p className="mt-2 text-xs text-muted-foreground">Se instala en su propia carpeta.</p>
    </>
  );
}
