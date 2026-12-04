import { Slider } from "@/components/ui/slider";
import { MEMORY_EXPLANATION } from "@/data/jvm-docs";
import { MAX_MEMORY_GB, MIN_MEMORY_GB } from "@/lib/jvm";
import { memoryAdvice, type AdviceTone } from "@/lib/jvm-advice";
import type { JvmSettings } from "@/lib/types";
import { cn } from "@/lib/utils";
import { GroupHeading } from "./GroupHeading";

const TONE_DOT: Record<AdviceTone, string> = {
  ok: "bg-success",
  info: "bg-muted-foreground",
  warning: "bg-warning",
};

interface MemoryControlProps {
  readonly settings: JvmSettings;
  readonly onChange: (change: Partial<JvmSettings>) => void;
}

export function MemoryControl({ settings, onChange }: MemoryControlProps) {
  const advice = memoryAdvice(settings.gc, settings.memoryGb, settings.alwaysPreTouch);
  return (
    <section aria-labelledby="java-memory">
      <GroupHeading id="java-memory">Memoria</GroupHeading>
      <div className="border-t border-border py-4">
        <div className="flex items-baseline justify-between gap-4">
          <p id="java-memory-label" className="font-medium">
            Memoria (RAM)
          </p>
          <output htmlFor="java-memory-slider" className="font-mono text-lg font-medium tabular-nums">
            {settings.memoryGb} GB
          </output>
        </div>
        <p className="mt-0.5 max-w-[60ch] text-sm text-muted-foreground">{MEMORY_EXPLANATION}</p>
        <Slider
          id="java-memory-slider"
          className="mt-5"
          min={MIN_MEMORY_GB}
          max={MAX_MEMORY_GB}
          step={1}
          value={[settings.memoryGb]}
          onValueChange={([gb]) => onChange({ memoryGb: gb })}
          aria-labelledby="java-memory-label"
        />
        <div className="mt-2 flex justify-between font-mono text-xs text-muted-foreground tabular-nums">
          <span>{MIN_MEMORY_GB} GB</span>
          <span>{MAX_MEMORY_GB} GB</span>
        </div>
        <p
          className={cn(
            "mt-4 flex items-start gap-2 text-sm",
            advice.tone === "warning" ? "text-warning" : "text-secondary-foreground",
          )}
          role="status"
        >
          <span aria-hidden className={cn("mt-[7px] size-2 shrink-0 rounded-full", TONE_DOT[advice.tone])} />
          {advice.text}
        </p>
      </div>
    </section>
  );
}
