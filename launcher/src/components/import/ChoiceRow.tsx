import { useId } from "react";
import { Switch } from "@/components/ui/switch";

interface ChoiceRowProps {
  readonly title: string;
  readonly description: string;
  readonly checked: boolean;
  readonly disabled?: boolean;
  readonly onChange: (checked: boolean) => void;
}

export function ChoiceRow({ title, description, checked, disabled = false, onChange }: ChoiceRowProps) {
  const id = useId();
  return (
    <li className="flex items-center gap-4 border-t border-border py-[11px]">
      <div className="min-w-0 flex-1">
        <p id={id} className="truncate font-medium" title={title}>
          {title}
        </p>
        <p className="text-sm text-muted-foreground">{description}</p>
      </div>
      <Switch checked={checked} disabled={disabled} onCheckedChange={onChange} aria-labelledby={id} />
    </li>
  );
}
