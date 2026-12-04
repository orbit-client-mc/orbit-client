import { RadioGroup as RadioGroupPrimitive } from "radix-ui";
import { cn } from "@/lib/utils";

export interface SegmentOption {
  readonly value: string;
  readonly label: string;
  /** What picking it does; `null` when it is not available, and `unavailable` says why. */
  readonly onSelect: (() => void) | null;
  readonly unavailable?: string;
}

interface SegmentsProps {
  readonly label: string;
  readonly value: string;
  readonly disabled: boolean;
  readonly options: readonly SegmentOption[];
  /** Each option takes an equal share of the width there is, instead of its own minimum. */
  readonly fill?: boolean;
}

/** One choice among a few, side by side. What does not work is shown, disabled, and says why. */
export function Segments({ label, value, disabled, options, fill = false }: SegmentsProps) {
  return (
    <RadioGroupPrimitive.Root
      aria-label={label}
      orientation="horizontal"
      value={value}
      disabled={disabled}
      onValueChange={(next) => options.find((option) => option.value === next)?.onSelect?.()}
      className="flex gap-1 rounded-lg border border-border p-1"
    >
      {options.map((option) => (
        <RadioGroupPrimitive.Item
          key={option.value}
          value={option.value}
          disabled={option.onSelect === null}
          title={option.onSelect === null ? (option.unavailable ?? "Todavía no está disponible") : undefined}
          className={cn(
            fill ? "min-w-0 flex-auto px-2" : "min-w-24 px-3",
            "rounded-md py-1 text-sm text-muted-foreground transition-colors outline-none hover:text-foreground focus-visible:ring-2 focus-visible:ring-ring/60 disabled:cursor-not-allowed disabled:opacity-40 disabled:hover:text-muted-foreground data-[state=checked]:bg-secondary data-[state=checked]:text-foreground",
          )}
        >
          {option.label}
        </RadioGroupPrimitive.Item>
      ))}
    </RadioGroupPrimitive.Root>
  );
}
