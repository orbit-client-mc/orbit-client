import { ChevronsUpDown } from "lucide-react";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuLabel,
  DropdownMenuRadioGroup,
  DropdownMenuRadioItem,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { cn } from "@/lib/utils";

export interface SelectOption {
  readonly value: string;
  readonly label: string;
  /** Smaller, after the label. */
  readonly detail?: string;
  /** Shown but not pickable. */
  readonly disabled?: boolean;
}

interface SelectProps {
  /** What is being picked, for screen readers and as the menu's heading. */
  readonly label: string;
  readonly value: string;
  readonly options: readonly SelectOption[];
  readonly disabled?: boolean;
  readonly onChange: (value: string) => void;
  readonly className?: string;
  readonly align?: "start" | "center" | "end";
  /** Said under the options. */
  readonly note?: string;
}

function showChosen(item: HTMLElement | null) {
  // After the menu has taken its place; before that there is nothing to scroll.
  if (item !== null) requestAnimationFrame(() => item.scrollIntoView({ block: "nearest" }));
}

/** A choice from a list that may be long, as a menu. */
export function Select(props: SelectProps) {
  const { label, value, options, disabled, onChange, className, align = "start", note } = props;
  const chosen = options.find((option) => option.value === value);
  return (
    <DropdownMenu>
      <DropdownMenuTrigger
        disabled={disabled}
        aria-label={`${label}: ${chosen?.label ?? "sin elegir"}`}
        className={cn(
          "flex h-9 min-w-0 items-center gap-2 rounded-lg border border-border px-3 text-sm transition-colors outline-none hover:bg-muted/60 focus-visible:ring-2 focus-visible:ring-ring/60 disabled:cursor-not-allowed disabled:opacity-40",
          className,
        )}
      >
        <span className="min-w-0 flex-1 truncate text-left">{chosen?.label ?? "Elegir…"}</span>
        {chosen?.detail !== undefined && (
          <span className="shrink-0 text-xs text-muted-foreground">{chosen.detail}</span>
        )}
        <ChevronsUpDown className="size-4 shrink-0 text-muted-foreground" aria-hidden />
      </DropdownMenuTrigger>
      <DropdownMenuContent align={align} className="max-h-72 w-auto max-w-80 min-w-(--radix-dropdown-menu-trigger-width)">
        <DropdownMenuLabel>{label}</DropdownMenuLabel>
        <DropdownMenuRadioGroup value={value} onValueChange={onChange}>
          {options.map((option) => (
            <DropdownMenuRadioItem
              key={option.value}
              value={option.value}
              disabled={option.disabled}
              // A long list opens showing what is chosen.
              ref={option.value === value ? showChosen : undefined}
            >
              <span className="truncate">{option.label}</span>
              {option.detail !== undefined && (
                <span className="ml-auto pl-3 text-xs whitespace-nowrap text-muted-foreground">{option.detail}</span>
              )}
            </DropdownMenuRadioItem>
          ))}
        </DropdownMenuRadioGroup>
        {note !== undefined && <p className="max-w-64 px-2 py-1.5 text-xs text-muted-foreground">{note}</p>}
      </DropdownMenuContent>
    </DropdownMenu>
  );
}
