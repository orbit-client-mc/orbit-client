import type { ReactNode } from "react";

interface TwoColumnsProps {
  readonly main: ReactNode;
  readonly aside: ReactNode;
}

/** The pane layout the settings tabs share: flat content on the left, a side column on the right. */
export function TwoColumns({ main, aside }: TwoColumnsProps) {
  return (
    <div className="grid grid-cols-[minmax(0,1fr)_280px] gap-10 lg:grid-cols-[minmax(0,1fr)_300px] lg:gap-12">
      <div className="min-w-0">{main}</div>
      <div className="sticky top-0 self-start">{aside}</div>
    </div>
  );
}
