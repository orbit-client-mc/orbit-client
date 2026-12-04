import { type ReactNode, useEffect, useRef } from "react";
import { cn } from "@/lib/utils";

interface BrowserProps {
  readonly list: ReactNode;
  /** The open project's page, over the list. */
  readonly project: ReactNode | null;
}

/**
 * A list and a page opened from it. The list stays in place underneath, so going back finds the
 * search, what was loaded and the scroll as they were.
 */
export function Browser({ list, project }: BrowserProps) {
  const isOpen = project !== null;
  // Where the keyboard was in the list, which going back returns it to.
  const lastFocused = useRef<HTMLElement | null>(null);
  useEffect(() => {
    if (!isOpen) lastFocused.current?.focus({ preventScroll: true });
  }, [isOpen]);
  return (
    <div className="relative min-h-0 flex-1">
      <div
        className={cn("flex h-full min-h-0 flex-col", isOpen && "invisible")}
        inert={isOpen}
        onFocus={(event) => {
          lastFocused.current = event.target;
        }}
      >
        {list}
      </div>
      {project !== null && <div className="absolute inset-0 bg-background">{project}</div>}
    </div>
  );
}
