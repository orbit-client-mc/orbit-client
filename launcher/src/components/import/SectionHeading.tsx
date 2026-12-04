import type { ReactNode } from "react";

interface SectionHeadingProps {
  readonly id: string;
  readonly label: string;
  readonly actions?: ReactNode;
}

export function SectionHeading({ id, label, actions }: SectionHeadingProps) {
  return (
    <div className="flex items-end justify-between gap-4 pt-[18px] pb-2">
      <h3 id={id} className="font-mono text-xs font-medium tracking-[0.08em] text-muted-foreground uppercase">
        {label}
      </h3>
      {actions}
    </div>
  );
}
