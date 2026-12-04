import { Trash2 } from "lucide-react";
import { useCallback, useState } from "react";
import { Browser } from "@/components/Browser";
import { Loading } from "@/components/Loading";
import { NoticeBar } from "@/components/NoticeBar";
import type { ProjectPreview } from "@/components/project/ProjectView";
import { ProjectSearchList } from "@/components/ProjectSearchList";
import { Button } from "@/components/ui/button";
import { Switch } from "@/components/ui/switch";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import type { ModsController } from "@/hooks/use-mods";
import { useProjectSearch } from "@/hooks/use-project-search";
import type { BrowseTab } from "@/lib/content";
import type { ContentApi } from "@/lib/content-api";
import type { ModLock } from "@/lib/mod-lock";
import { describeModsError, describeSource, installedProjects, type InstalledMod } from "@/lib/mods";
import type { ModsApi } from "@/lib/mods-api";
import { cn } from "@/lib/utils";
import { DestinationSelect } from "./DestinationSelect";
import { type DestinationChoice, ModProject } from "./ModProject";

interface ModsSectionProps extends DestinationChoice {
  readonly api: ModsApi;
  /** What the destination has. It outlives this screen, so leaving loses no result. */
  readonly mods: ModsController;
  readonly content: ContentApi;
  /** What an open game forbids in the destination. */
  readonly lock: ModLock;
  /** Said when Play launches something else than where mods are going. */
  readonly playNote: string | null;
  readonly tab: BrowseTab;
  readonly onTabChange: (tab: BrowseTab) => void;
}

interface OpenProject {
  readonly projectId: string;
  readonly preview: ProjectPreview | null;
}

/** Mods: finding them on Modrinth, their pages, and what each instance has. */
export function ModsSection(props: ModsSectionProps) {
  const { api, mods, content, lock, playNote, tab, onTabChange, ...choice } = props;
  const { destination } = choice;
  const find = useCallback(
    (query: string, offset: number) => api.search(destination.target, query, offset),
    [api, destination.target],
  );
  const search = useProjectSearch(find, describeModsError);
  const [open, setOpen] = useState<OpenProject | null>(null);
  const isInstallLocked = !lock.canInstall || mods.working !== null;
  const isEditLocked = !lock.canEdit || mods.working !== null;
  const present = installedProjects(mods.installed ?? []);

  const list = (
    <Tabs value={tab} onValueChange={(next) => onTabChange(next as BrowseTab)} className="min-h-0 flex-1 gap-2">
      <div className="flex shrink-0 items-center justify-between gap-3">
        <TabsList className="group-data-horizontal/tabs:h-10 rounded-[10px] border border-border p-1">
          <TabsTrigger value="search" className="rounded-[7px] px-4">
            Explorar
          </TabsTrigger>
          <TabsTrigger value="installed" className="rounded-[7px] px-4">
            Instalados{mods.installed === null ? "" : ` (${mods.installed.length})`}
          </TabsTrigger>
        </TabsList>
        <div className="flex min-w-0 items-center gap-3">
          <span className="shrink-0 text-sm text-muted-foreground">Instalar en</span>
          <DestinationSelect
            {...choice}
            value={destination}
            versions={null}
            disabled={mods.working !== null}
            layout="row"
          />
        </div>
      </div>
      {/* On its own line: beside the destination there is no room for it in the smallest window. */}
      {playNote !== null && <p className="shrink-0 text-right text-xs text-muted-foreground">{playNote}</p>}
      <TabsContent value="search" className="flex min-h-0 flex-col gap-2">
        <ProjectSearchList
          search={search}
          placeholder="Buscar mods en Modrinth…"
          emptyText={`No hay mods con ese nombre para Minecraft ${destination.minecraft}.`}
          onOpen={(hit) => setOpen({ projectId: hit.projectId, preview: hit })}
          action={(hit) => {
            const isAdding = mods.working === hit.projectId;
            const isInstalled = present.has(hit.projectId);
            return (
              <Button
                variant={isInstalled ? "ghost" : "secondary"}
                disabled={isInstalled || isInstallLocked || mods.installed === null}
                onClick={() => mods.install(hit.projectId)}
                className="min-w-24"
              >
                {isAdding ? "Instalando…" : isInstalled ? "Instalado" : "Instalar"}
              </Button>
            );
          }}
        />
      </TabsContent>
      <TabsContent value="installed" className="min-h-0 overflow-y-auto pb-8">
        <Installed mods={mods} isLocked={isEditLocked} onOpen={(id) => setOpen({ projectId: id, preview: null })} />
      </TabsContent>
    </Tabs>
  );

  return (
    <>
      {lock.note !== null && (
        <p className="shrink-0 border-b border-border py-2 text-sm text-muted-foreground">{lock.note}</p>
      )}
      {mods.notice !== null && (
        <NoticeBar notice={mods.notice} onDismiss={mods.dismissNotice} className="shrink-0 border-b border-border" />
      )}
      <Browser
        list={list}
        project={
          open === null ? null : (
            <ModProject
              key={open.projectId}
              content={content}
              projectId={open.projectId}
              preview={open.preview}
              mods={mods}
              isLocked={isInstallLocked}
              lockNote={lock.note}
              onBack={() => setOpen(null)}
              {...choice}
            />
          )
        }
      />
    </>
  );
}

interface InstalledProps {
  readonly mods: ModsController;
  readonly isLocked: boolean;
  readonly onOpen: (projectId: string) => void;
}

function Installed({ mods, isLocked, onOpen }: InstalledProps) {
  if (mods.installed === null) return <Loading label="Leyendo la carpeta de mods…" />;
  if (mods.installed.length === 0) {
    return <p className="py-6 text-sm text-muted-foreground">Todavía no hay mods. Búscalos en Explorar.</p>;
  }
  return (
    <ul className="divide-y divide-border">
      {mods.installed.map((mod) => (
        <InstalledRow key={`${mod.source}:${mod.file}`} mod={mod} mods={mods} isLocked={isLocked} onOpen={onOpen} />
      ))}
    </ul>
  );
}

function InstalledRow({ mod, mods, isLocked, onOpen }: InstalledProps & { readonly mod: InstalledMod }) {
  const { projectId } = mod;
  const name = (
    <>
      <span className={cn("block truncate text-sm", !mod.enabled && "text-muted-foreground line-through")}>
        {mod.file}
      </span>
      <span className="block text-xs text-muted-foreground">{describeSource(mod)}</span>
    </>
  );
  return (
    <li className="flex items-center gap-4 py-2.5">
      {projectId === null ? (
        <div className="min-w-0 flex-1 select-text">{name}</div>
      ) : (
        <button
          type="button"
          title="Ver su página"
          onClick={() => onOpen(projectId)}
          className="min-w-0 flex-1 rounded-md text-left outline-none hover:bg-muted/40 focus-visible:ring-2 focus-visible:ring-ring/60"
        >
          {name}
        </button>
      )}
      {mod.removable && (
        <Button
          variant="ghost"
          size="icon-sm"
          disabled={isLocked}
          aria-label={`Quitar ${mod.file}`}
          title="Quitar"
          onClick={() => mods.remove(mod.file)}
        >
          <Trash2 aria-hidden />
        </Button>
      )}
      {mod.toggleable && (
        <Switch
          checked={mod.enabled}
          disabled={isLocked}
          aria-label={`${mod.enabled ? "Desactivar" : "Activar"} ${mod.file}`}
          onCheckedChange={(enabled) => mods.setEnabled(mod.file, enabled)}
        />
      )}
    </li>
  );
}
