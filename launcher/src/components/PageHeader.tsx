import type { ReactNode } from "react";

interface PageHeaderProps {
  readonly title: string;
  /** Before the title, such as a way back. */
  readonly lead?: ReactNode;
  /** At the end of the row. */
  readonly children?: ReactNode;
}

/** The title row every page but the home one starts with; it keeps its height with or without a button. */
export function PageHeader({ title, lead, children }: PageHeaderProps) {
  return (
    <header className="flex min-h-12 shrink-0 items-center gap-3">
      {lead}
      <h1 className="truncate text-[28px] leading-[1.15] font-semibold tracking-tight">{title}</h1>
      {children}
    </header>
  );
}
