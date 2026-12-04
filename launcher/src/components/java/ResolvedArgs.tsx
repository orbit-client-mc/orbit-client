import { Check, Copy, Lock } from "lucide-react";
import { Button } from "@/components/ui/button";
import { useCopy } from "@/hooks/use-copy";
import { jvmArgs, type ArgSource, resolveJvmArgs } from "@/lib/jvm";
import type { JvmSettings } from "@/lib/types";
import { GroupHeading } from "./GroupHeading";

const SOURCE_LABEL: Record<ArgSource, string> = {
  required: "Obligatorio",
  memory: "Memoria",
  tuning: "Ajuste",
  collector: "Recolector",
  custom: "Tuyo",
};

/** Quotes an argument that contains spaces so the copied line can be pasted into a terminal. */
function quoteIfNeeded(arg: string): string {
  return /\s/.test(arg) ? `"${arg}"` : arg;
}

export function ResolvedArgs({ settings }: { readonly settings: JvmSettings }) {
  const resolved = resolveJvmArgs(settings);
  const { copied, copy } = useCopy();
  const copyLine = () => copy(jvmArgs(settings).map(quoteIfNeeded).join(" "));

  return (
    <section aria-labelledby="java-resolved">
      <GroupHeading
        id="java-resolved"
        trailing={
          <Button variant="outline" size="sm" onClick={copyLine} className="h-8 rounded-[8px] px-3">
            {copied ? <Check aria-hidden /> : <Copy aria-hidden />}
            {copied ? "Copiado" : "Copiar"}
          </Button>
        }
      >
        Línea de comandos final
      </GroupHeading>
      <p className="max-w-[60ch] border-t border-border pt-3 pb-1 text-sm text-muted-foreground">
        Esto es exactamente lo que se le pasa a Java al pulsar Jugar, con lo que hace cada argumento.
      </p>
      <ul>
        {resolved.map((entry) => (
          <li key={`${entry.source}-${entry.arg}`} className="flex items-start gap-4 border-t border-border py-2.5">
            <div className="min-w-0 flex-1">
              <p className="font-mono text-[13px] break-all">{entry.arg}</p>
              <p className="mt-0.5 max-w-[60ch] text-sm text-muted-foreground">{entry.explanation}</p>
            </div>
            <span className="mt-0.5 inline-flex shrink-0 items-center gap-1 rounded-full bg-secondary px-2.5 py-0.5 text-xs font-medium text-secondary-foreground">
              {entry.locked ? <Lock className="size-3" aria-hidden /> : null}
              {SOURCE_LABEL[entry.source]}
            </span>
          </li>
        ))}
      </ul>
    </section>
  );
}
