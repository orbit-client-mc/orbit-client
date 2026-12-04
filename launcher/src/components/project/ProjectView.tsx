import { ArrowLeft, ExternalLink } from "lucide-react";
import { type ReactNode, useCallback, useState } from "react";
import { Loading } from "@/components/Loading";
import { ProjectIcon } from "@/components/ProjectSearchList";
import { Button } from "@/components/ui/button";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import type { Loaded, ProjectData } from "@/hooks/use-project";
import { describeDate, modrinthPageUrl, type ProjectVersion } from "@/lib/content";
import { describeDownloads, type ModHit } from "@/lib/mods";
import { Description } from "./Description";
import { Gallery } from "./Gallery";
import { VersionList } from "./VersionList";

/** What is already known from the search, shown until the page arrives. */
export type ProjectPreview = Pick<ModHit, "title" | "author" | "description" | "iconUrl" | "downloads">;

interface ProjectViewProps {
  readonly projectId: string;
  readonly data: ProjectData;
  /** `null` when the project was opened from what is installed. */
  readonly preview: ProjectPreview | null;
  readonly onBack: () => void;
  readonly openLink: (url: string) => Promise<void>;
  /** The side panel: where and what to install. */
  readonly panel: ReactNode;
  /** The Minecraft the version list starts filtered to. */
  readonly versionsMinecraft: string | null;
  readonly versionAction: (version: ProjectVersion) => ReactNode;
}

/** A mod's or a modpack's page: what it is on the left, how to get it on the right. */
export function ProjectView({
  projectId,
  data,
  preview,
  onBack,
  openLink,
  panel,
  versionsMinecraft,
  versionAction,
}: ProjectViewProps) {
  const [linkError, setLinkError] = useState<string | null>(null);
  const open = useCallback(
    (url: string) => {
      setLinkError(null);
      openLink(url).catch(() => setLinkError("No se pudo abrir el navegador."));
    },
    [openLink],
  );
  const page = data.page.value;
  const title = page?.title ?? preview?.title ?? "Cargando…";
  const summary = page?.description ?? preview?.description ?? "";
  const downloads = page?.downloads ?? preview?.downloads;
  const versions = data.versions.value;
  const images = page?.gallery ?? [];

  return (
    <article className="flex h-full min-h-0 flex-col">
      <header className="flex shrink-0 items-start gap-3 border-b border-border pb-3">
        <Button variant="ghost" size="icon" aria-label="Volver a la lista" onClick={onBack} autoFocus>
          <ArrowLeft aria-hidden />
        </Button>
        <ProjectIcon url={page?.iconUrl ?? preview?.iconUrl ?? null} className="size-14 rounded-xl" />
        <div className="min-w-0 flex-1">
          <h2 className="truncate text-xl font-semibold tracking-tight">
            {title}
            {preview !== null && <span className="text-sm font-normal text-muted-foreground"> de {preview.author}</span>}
          </h2>
          <p className="line-clamp-2 text-sm text-muted-foreground">{summary}</p>
          <p className="truncate text-xs text-muted-foreground/70">
            {[
              downloads === undefined ? null : describeDownloads(downloads),
              page === null ? null : `${new Intl.NumberFormat("es-ES").format(page.followers)} seguidores`,
              page === null ? null : page.categories.join(", "),
            ]
              .filter(Boolean)
              .join(" · ")}
          </p>
          {linkError !== null && <p className="text-xs text-destructive">{linkError}</p>}
        </div>
        <Button variant="outline" size="sm" onClick={() => open(modrinthPageUrl(projectId))}>
          <ExternalLink aria-hidden />
          Ver en Modrinth
        </Button>
      </header>

      <div className="grid min-h-0 flex-1 grid-cols-[minmax(0,1fr)_16rem] gap-5">
        <Tabs defaultValue="description" className="min-h-0 gap-0 pt-3">
          <TabsList>
            <TabsTrigger value="description" className="px-4">
              Descripción
            </TabsTrigger>
            <TabsTrigger value="versions" className="px-4">
              Versiones{versions === null ? "" : ` (${versions.length})`}
            </TabsTrigger>
            <TabsTrigger value="gallery" className="px-4">
              Galería{images.length === 0 ? "" : ` (${images.length})`}
            </TabsTrigger>
          </TabsList>
          <TabsContent value="description" className="min-h-0 overflow-y-auto pr-2 pb-8">
            <Waiting loaded={data.page} label="Leyendo la página…">
              {(loaded) =>
                loaded.body.trim() === "" ? (
                  <p className="py-6 text-sm text-muted-foreground">El autor no ha escrito una descripción.</p>
                ) : (
                  <Description body={loaded.body} onOpenLink={open} />
                )
              }
            </Waiting>
          </TabsContent>
          <TabsContent value="versions" className="min-h-0 overflow-y-auto pr-2 pb-8">
            <Waiting loaded={data.versions} label="Leyendo las versiones…">
              {(loaded) => (
                // Mounted anew when the destination's Minecraft changes, to filter by it again.
                <VersionList
                  key={versionsMinecraft ?? "all"}
                  versions={loaded}
                  initialMinecraft={versionsMinecraft}
                  action={versionAction}
                />
              )}
            </Waiting>
          </TabsContent>
          <TabsContent value="gallery" className="min-h-0 overflow-y-auto pr-2 pb-8">
            <Waiting loaded={data.page} label="Leyendo la página…">
              {(loaded) => <Gallery images={loaded.gallery} />}
            </Waiting>
          </TabsContent>
        </Tabs>

        <aside className="min-h-0 overflow-y-auto border-l border-border pb-8 pl-5">
          {panel}
          {page !== null && (
            <dl className="mt-5 space-y-2 border-t border-border pt-4 text-xs">
              <Fact term="Licencia" value={page.license} />
              <Fact term="Actualizado" value={describeDate(page.updated)} />
              <Fact term="Publicado" value={describeDate(page.published)} />
            </dl>
          )}
        </aside>
      </div>
    </article>
  );
}

interface WaitingProps<T> {
  readonly loaded: Loaded<T>;
  readonly label: string;
  readonly children: (value: T) => ReactNode;
}

/** The same three states for everything read from Modrinth: on its way, failed, here. */
export function Waiting<T>({ loaded, label, children }: WaitingProps<T>) {
  if (loaded.error !== null) {
    return (
      <div className="py-4">
        <p role="alert" className="text-sm text-destructive">
          {loaded.error}
        </p>
        <Button variant="outline" size="sm" className="mt-2" onClick={loaded.retry}>
          Reintentar
        </Button>
      </div>
    );
  }
  if (loaded.value === null) return <Loading label={label} />;
  return children(loaded.value);
}

function Fact({ term, value }: { readonly term: string; readonly value: string | null }) {
  if (!value) return null;
  return (
    <div className="flex justify-between gap-3">
      <dt className="text-muted-foreground">{term}</dt>
      <dd className="min-w-0 truncate text-right" title={value}>
        {value}
      </dd>
    </div>
  );
}
