import { Loading } from "@/components/Loading";
import { Button } from "@/components/ui/button";
import type { PacksController } from "@/hooks/use-packs";
import { describePackProgress } from "@/lib/packs";

/** The modpack being installed, wherever on the Mods screen the player is. */
export function InstallProgressRow({ controller }: { readonly controller: PacksController }) {
  const { installing } = controller;
  if (installing === null) return null;
  return (
    <div className="flex shrink-0 items-center gap-3 border-b border-border pb-2">
      <div role="status" className="min-w-0 flex-1">
        <p className="truncate text-sm">Instalando {installing.title}</p>
        <Loading label={installing.isCancelling ? "Cancelando…" : describePackProgress(installing.progress)} />
      </div>
      <Button variant="outline" size="sm" disabled={installing.isCancelling} onClick={controller.cancelInstall}>
        Cancelar
      </Button>
    </div>
  );
}
