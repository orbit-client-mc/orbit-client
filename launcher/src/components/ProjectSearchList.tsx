import type { ReactNode } from "react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import type { ProjectSearch } from "@/hooks/use-project-search";
import { describeDownloads, type ModHit } from "@/lib/mods";
import { cn } from "@/lib/utils";
import { Loading } from "./Loading";

interface ProjectSearchListProps {
  readonly search: ProjectSearch;
  readonly placeholder: string;
  readonly emptyText: string;
  /** Opens a result's page. */
  readonly onOpen: (hit: ModHit) => void;
  /** The button at the end of a result. */
  readonly action: (hit: ModHit) => ReactNode;
}

/** A Modrinth search box with its results; everything Modrinth says is shown as plain text. */
export function ProjectSearchList({ search, placeholder, emptyText, onOpen, action }: ProjectSearchListProps) {
  const { results, searching } = search;
  const hasMore = results !== null && results.hits.length < results.total;
  return (
    <>
      <Input
        type="search"
        value={search.query}
        maxLength={100}
        placeholder={placeholder}
        aria-label={placeholder}
        onChange={(event) => search.setQuery(event.target.value)}
        className="h-10 shrink-0"
      />
      <div className="min-h-0 flex-1 overflow-y-auto pb-8">
        {search.searchError !== null && <p className="py-3 text-sm text-destructive">{search.searchError}</p>}
        {results !== null && results.hits.length === 0 && !searching && (
          <p className="py-6 text-sm text-muted-foreground">{emptyText}</p>
        )}
        <ul className="divide-y divide-border">
          {results?.hits.map((hit) => (
            <li key={hit.projectId} className="flex items-center gap-3 py-3">
              {/* The whole result opens its page; the button beside it installs without looking. */}
              <button
                type="button"
                onClick={() => onOpen(hit)}
                className="flex min-w-0 flex-1 items-center gap-3 rounded-lg text-left outline-none hover:bg-muted/40 focus-visible:ring-2 focus-visible:ring-ring/60"
              >
                <ProjectIcon url={hit.iconUrl} className="size-12" />
                <span className="min-w-0 flex-1">
                  <span className="block truncate text-sm">
                    <span className="font-medium">{hit.title}</span>
                    <span className="text-muted-foreground"> de {hit.author}</span>
                  </span>
                  <span className="line-clamp-2 text-xs text-muted-foreground">{hit.description}</span>
                  <span className="block text-xs text-muted-foreground/70">{describeDownloads(hit.downloads)}</span>
                </span>
              </button>
              {action(hit)}
            </li>
          ))}
        </ul>
        {searching && <Loading label="Buscando…" />}
        {hasMore && !searching && (
          <Button variant="outline" className="mt-3" onClick={search.loadMore}>
            Cargar más
          </Button>
        )}
      </div>
    </>
  );
}

export function ProjectIcon({ url, className }: { readonly url: string | null; readonly className?: string }) {
  const frame = cn("size-10 shrink-0 rounded-lg bg-muted", className);
  if (url === null) return <span aria-hidden className={frame} />;
  return (
    <img
      src={url}
      alt=""
      loading="lazy"
      referrerPolicy="no-referrer"
      className={cn(frame, "object-cover")}
    />
  );
}
