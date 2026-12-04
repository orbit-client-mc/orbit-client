import { Trash2 } from "lucide-react";
import { useCallback, useState } from "react";
import { Browser } from "@/components/Browser";
import { Loading } from "@/components/Loading";
import type { ProjectPreview } from "@/components/project/ProjectView";
import { ProjectIcon, ProjectSearchList } from "@/components/ProjectSearchList";
import { Select } from "@/components/Select";
import { Button } from "@/components/ui/button";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { useProjectSearch } from "@/hooks/use-project-search";
import type { BrowseTab } from "@/lib/content";
import type { ContentApi } from "@/lib/content-api";
import { describePackError, describePackProblem, packName, type PackSummary } from "@/lib/packs";
import type { PacksApi } from "@/lib/packs-api";
import { useGameVersions } from "@/hooks/use-game-versions";
import { newestFirst, ORBIT_MODS_VERSION, packIdOf, packTarget } from "@/lib/targets";
import { cn } from "@/lib/utils";
import { type PackActions, PackProject } from "./PackProject";
import { RemovePackDialog } from "./RemovePackDialog";

interface PacksSectionProps extends Omit<PackActions, "onRemove"> {
  readonly api: PacksApi;
  readonly content: ContentApi;
  readonly tab: BrowseTab;
  readonly onTabChange: (tab: BrowseTab) => void;
  readonly onRemoved: (id: string) => void;
}

interface OpenProject {
  readonly projectId: string;
  readonly preview: ProjectPreview | null;
}

/** Modpacks: finding them on Modrinth, their pages, and the ones installed. */
export function PacksSection({ api, content, tab, onTabChange, onRemoved, ...given }: PacksSectionProps) {
  const { controller, playTarget } = given;
  const [removing, setRemoving] = useState<PackSummary | null>(null);
  const [open, setOpen] = useState<OpenProject | null>(null);
  const { versions: gameVersions } = useGameVersions();
  // Starts on the Minecraft of the pack being played, if there is one.
  const [version, setVersion] = useState<string>(
    () => controller.packs?.find((pack) => pack.id === packIdOf(playTarget))?.minecraft ?? ORBIT_MODS_VERSION,
  );
  const find = useCallback((query: string, offset: number) => api.search(version, query, offset), [api, version]);
  const search = useProjectSearch(find, describePackError);
  const actions: PackActions = { ...given, onRemove: setRemoving };
  const installed = new Set(controller.packs?.map((pack) => pack.id));
  const count = controller.packs === null ? "" : ` (${controller.packs.length})`;

  const list = (
    <Tabs value={tab} onValueChange={(next) => onTabChange(next as BrowseTab)} className="min-h-0 flex-1 gap-2">
      <div className="flex shrink-0 items-center justify-between gap-3">
        <TabsList className="group-data-horizontal/tabs:h-10 rounded-[10px] border border-border p-1">
          <TabsTrigger value="search" className="rounded-[7px] px-4">
            Explorar
          </TabsTrigger>
          <TabsTrigger value="installed" className="rounded-[7px] px-4">
            Instalados{count}
          </TabsTrigger>
        </TabsList>
        {tab === "search" && (
          <Select
            label="Versión de Minecraft"
            value={version}
            options={newestFirst([...gameVersions, version]).map((candidate) => ({
              value: candidate,
              label: `Minecraft ${candidate}`,
            }))}
            onChange={setVersion}
            align="end"
            className="w-48"
          />
        )}
      </div>
      <TabsContent value="search" className="flex min-h-0 flex-col gap-2">
        <ProjectSearchList
          search={search}
          placeholder="Buscar modpacks en Modrinth…"
          emptyText="No hay modpacks de Fabric con ese nombre para esta versión."
          onOpen={(hit) => setOpen({ projectId: hit.projectId, preview: hit })}
          action={(hit) => {
            const isAdding = controller.installing?.projectId === hit.projectId;
            const isInstalled = installed.has(hit.projectId);
            return (
              <Button
                variant={isInstalled ? "ghost" : "secondary"}
                disabled={isInstalled || controller.installing !== null || controller.packs === null}
                onClick={() => given.onInstall(hit.projectId, hit.title, version)}
                className="min-w-24"
              >
                {isAdding ? "Instalando…" : isInstalled ? "Instalado" : "Instalar"}
              </Button>
            );
          }}
        />
      </TabsContent>
      <TabsContent value="installed" className="min-h-0 overflow-y-auto pb-8">
        <InstalledPacks {...actions} onOpen={(id) => setOpen({ projectId: id, preview: null })} />
      </TabsContent>
    </Tabs>
  );

  return (
    <>
      <Browser
        list={list}
        project={
          open === null ? null : (
            <PackProject
              key={open.projectId}
              content={content}
              projectId={open.projectId}
              preview={open.preview}
              preferred={version}
              onBack={() => setOpen(null)}
              {...actions}
            />
          )
        }
      />
      {removing !== null && (
        <RemovePackDialog
          key={removing.id}
          pack={removing}
          controller={controller}
          onRemoved={onRemoved}
          onClose={() => setRemoving(null)}
        />
      )}
    </>
  );
}

function InstalledPacks({
  controller,
  playTarget,
  isGameBusy,
  onChoose,
  onRemove,
  onOpen,
}: PackActions & { readonly onOpen: (id: string) => void }) {
  if (controller.packs === null) return <Loading label="Leyendo tus modpacks…" />;
  if (controller.packs.length === 0) {
    return <p className="py-6 text-sm text-muted-foreground">Aún no tienes modpacks. Búscalos en Explorar.</p>;
  }
  return (
    <ul className="divide-y divide-border">
      {controller.packs.map((pack) => {
        const isChosen = packIdOf(playTarget) === pack.id;
        // A newer launcher may keep the player's things where this one does not know to look.
        const isNewer = pack.problem === "newerSchema";
        return (
          <li key={pack.id} className="flex items-center gap-3 py-2.5">
            <button
              type="button"
              onClick={() => onOpen(pack.id)}
              className="flex min-w-0 flex-1 items-center gap-3 rounded-lg text-left outline-none hover:bg-muted/40 focus-visible:ring-2 focus-visible:ring-ring/60"
            >
              <ProjectIcon url={pack.iconUrl} />
              <span className="min-w-0 flex-1">
                <span className="block truncate text-sm font-medium">{packName(pack)}</span>
                <span
                  className={cn("block text-xs", pack.problem === null ? "text-muted-foreground" : "text-destructive")}
                >
                  {pack.problem === null
                    ? `Minecraft ${pack.minecraft} · versión ${pack.versionNumber}`
                    : describePackProblem(pack.problem)}
                </span>
              </span>
            </button>
            {pack.problem === null && (
              <Button
                variant={isChosen ? "ghost" : "secondary"}
                size="sm"
                disabled={isChosen || isGameBusy}
                onClick={() => onChoose(packTarget(pack.id))}
              >
                {isChosen ? "Elegido" : "Elegir"}
              </Button>
            )}
            <Button
              variant="ghost"
              size="icon-sm"
              disabled={isGameBusy || isNewer}
              aria-label={`Quitar ${packName(pack)}`}
              title={
                isNewer ? "Actualiza el launcher para quitarlo" : isGameBusy ? "Cierra el juego para quitarlo" : "Quitar"
              }
              onClick={() => onRemove(pack)}
            >
              <Trash2 aria-hidden />
            </Button>
          </li>
        );
      })}
    </ul>
  );
}
