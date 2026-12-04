import type { ReactNode } from "react";

interface GroupHeadingProps {
  readonly id: string;
  readonly children: ReactNode;
  readonly trailing?: ReactNode;
}

/** The mono group header every list in the launcher uses, with an optional action on the right. */
export function GroupHeading({ id, children, trailing }: GroupHeadingProps) {
  return (
    <div className="flex items-center justify-between pt-[22px] pb-2">
      <h3 id={id} className="font-mono text-xs font-medium tracking-[0.08em] text-muted-foreground uppercase">
        {children}
      </h3>
      {trailing}
    </div>
  );
}
