import { type LucideIcon, Newspaper, Play, Puzzle, Settings } from "lucide-react";
import type { ReactNode } from "react";
import { cn } from "@/lib/utils";
import { OrbitMark } from "./OrbitMark";

export type PageId = "play" | "mods" | "news" | "settings";

const PAGES: readonly { readonly id: PageId; readonly label: string; readonly icon: LucideIcon }[] = [
  { id: "play", label: "Jugar", icon: Play },
  { id: "mods", label: "Mods", icon: Puzzle },
  { id: "news", label: "Novedades", icon: Newspaper },
  { id: "settings", label: "Ajustes", icon: Settings },
];

interface SidebarProps {
  readonly page: PageId;
  readonly onNavigate: (page: PageId) => void;
  /** The account row, rendered at the foot of the sidebar. */
  readonly footer: ReactNode;
  /** Shown just above the account row, when there is something to say. */
  readonly notice?: ReactNode;
}

export function Sidebar({ page, onNavigate, footer, notice }: SidebarProps) {
  return (
    <aside className="flex h-full flex-col border-r border-border px-3 pt-1.5 pb-4">
      <div className="flex items-center gap-3 px-3 pb-6">
        <OrbitMark className="size-7" />
        <span className="text-lg font-semibold tracking-tight">orbit</span>
      </div>

      <nav aria-label="Secciones" className="flex flex-col gap-1">
        {PAGES.map(({ id, label, icon: Icon }) => (
          <button
            key={id}
            type="button"
            aria-current={id === page ? "page" : undefined}
            onClick={() => onNavigate(id)}
            className={cn(
              "flex h-10 items-center gap-3 rounded-[10px] px-3 text-left text-sm font-medium transition-colors focus-visible:ring-2 focus-visible:ring-ring/60 focus-visible:outline-none",
              id === page ? "bg-muted text-foreground" : "text-muted-foreground hover:bg-muted/60 hover:text-foreground",
            )}
          >
            <Icon aria-hidden className="size-4" />
            {label}
          </button>
        ))}
      </nav>

      <div className="mt-auto">
        {notice}
        <div className="border-t border-border pt-3">{footer}</div>
      </div>
    </aside>
  );
}
