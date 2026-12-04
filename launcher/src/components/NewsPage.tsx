import { Newspaper } from "lucide-react";
import { PageHeader } from "./PageHeader";

/** There is no news source yet, so the page says so instead of showing made-up entries. */
export function NewsPage() {
  return (
    <main className="flex h-full min-h-0 flex-col overflow-y-auto px-9 pt-2.5 pb-8">
      <PageHeader title="Novedades" />
      <div className="mt-[22px] flex items-start gap-4 border-t border-border pt-6">
        <Newspaper aria-hidden className="mt-0.5 size-5 shrink-0 text-muted-foreground" />
        <div className="max-w-[460px]">
          <p className="font-medium">Todavía no hay novedades</p>
          <p className="mt-1 text-sm text-muted-foreground">
            Cuando publiquemos cambios de Orbit client, los verás aquí.
          </p>
        </div>
      </div>
    </main>
  );
}
