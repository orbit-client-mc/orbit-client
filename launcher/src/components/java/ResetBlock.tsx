import { RotateCcw } from "lucide-react";
import { Button } from "@/components/ui/button";
import { hasBlockingIssue, parseExtraArgs } from "@/lib/extra-args";
import { isRecommended } from "@/lib/jvm";
import type { JvmSettings } from "@/lib/types";
import { cn } from "@/lib/utils";

interface ResetBlockProps {
  readonly settings: JvmSettings;
  readonly onReset: () => void;
}

/** The side column of the Java tab: whether the settings are safe, and the way back. */
export function ResetBlock({ settings, onReset }: ResetBlockProps) {
  const blocked = hasBlockingIssue(parseExtraArgs(settings.extraArgs, settings.gc));
  const recommended = isRecommended(settings);
  return (
    <div className="mt-[18px] border-t border-border pt-4">
      <p className="flex items-start gap-2 text-sm text-secondary-foreground" role="status">
        <span
          aria-hidden
          className={cn("mt-[7px] size-2 shrink-0 rounded-full", blocked ? "bg-destructive" : "bg-success")}
        />
        {blocked
          ? "Hay errores en los argumentos extra. Corrígelos para poder jugar."
          : recommended
            ? "Estás usando los ajustes recomendados."
            : "Ajustes personalizados, sin errores."}
      </p>
      <Button
        variant="outline"
        onClick={onReset}
        disabled={recommended}
        className="mt-3 h-9 w-full rounded-[10px]"
      >
        <RotateCcw aria-hidden />
        Restablecer a lo recomendado
      </Button>
      <p className="mt-2 text-xs text-muted-foreground">
        Vuelve a ZGC con 3 GB y los ajustes medidos, y borra tus argumentos extra.
      </p>
    </div>
  );
}
