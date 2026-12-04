import { Badge } from "@/components/ui/badge";
import { RadioGroup, RadioGroupItem } from "@/components/ui/radio-group";
import { GC_INTRO, GC_OPTIONS } from "@/data/jvm-docs";
import type { GcPreset, JvmSettings } from "@/lib/types";
import { GroupHeading } from "./GroupHeading";

interface CollectorControlProps {
  readonly settings: JvmSettings;
  readonly onChange: (change: Partial<JvmSettings>) => void;
}

export function CollectorControl({ settings, onChange }: CollectorControlProps) {
  return (
    <section aria-labelledby="java-collector">
      <GroupHeading id="java-collector">Recolector de basura</GroupHeading>
      <p className="max-w-[60ch] border-t border-border pt-3 pb-1 text-sm text-muted-foreground">{GC_INTRO}</p>
      <RadioGroup
        value={settings.gc}
        onValueChange={(value) => onChange({ gc: value as GcPreset })}
        aria-labelledby="java-collector"
        className="gap-0"
      >
        {GC_OPTIONS.map((option) => (
          <label
            key={option.id}
            htmlFor={`gc-${option.id}`}
            className="flex cursor-pointer items-start gap-3 border-t border-border py-[13px]"
          >
            <RadioGroupItem value={option.id} id={`gc-${option.id}`} className="mt-1" />
            <span className="min-w-0 flex-1">
              <span className="flex items-center gap-2 font-medium">
                {option.title}
                {option.recommended ? (
                  <Badge variant="secondary" className="px-2.5 text-xs font-medium">
                    Recomendado
                  </Badge>
                ) : null}
              </span>
              <span className="block max-w-[60ch] text-sm text-muted-foreground">{option.summary}</span>
            </span>
          </label>
        ))}
      </RadioGroup>
    </section>
  );
}
