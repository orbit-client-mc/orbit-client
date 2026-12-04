import { Switch } from "@/components/ui/switch";
import { TUNING_FLAGS } from "@/data/jvm-docs";
import type { JvmSettings } from "@/lib/types";
import { GroupHeading } from "./GroupHeading";

interface TuningControlsProps {
  readonly settings: JvmSettings;
  readonly onChange: (change: Partial<JvmSettings>) => void;
}

export function TuningControls({ settings, onChange }: TuningControlsProps) {
  return (
    <section aria-labelledby="java-tuning">
      <GroupHeading id="java-tuning">Ajustes de rendimiento</GroupHeading>
      <ul>
        {TUNING_FLAGS.map((flag) => {
          const labelId = `tuning-${flag.key}`;
          return (
            <li key={flag.key} className="flex items-center gap-4 border-t border-border py-[13px]">
              <div className="min-w-0 flex-1">
                <p id={labelId} className="font-medium">
                  {flag.title}
                </p>
                <p className="font-mono text-xs text-muted-foreground">{flag.flag}</p>
                <p className="mt-0.5 max-w-[60ch] text-sm text-muted-foreground">{flag.explanation}</p>
              </div>
              <Switch
                checked={settings[flag.key]}
                onCheckedChange={(checked) => onChange({ [flag.key]: checked })}
                aria-labelledby={labelId}
              />
            </li>
          );
        })}
      </ul>
    </section>
  );
}
