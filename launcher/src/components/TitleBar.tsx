import { isTauri } from "@tauri-apps/api/core";
import { getCurrentWindow } from "@tauri-apps/api/window";
import { Copy, Minus, Square, X } from "lucide-react";
import { type ReactNode, useEffect, useState } from "react";
import { cn } from "@/lib/utils";

/**
 * The window's own title bar, drawn by the app instead of Windows: the whole strip drags the window (double click
 * maximizes) and the three controls sit on the right, the size and order Windows uses. The left part continues the
 * sidebar's edge so the bar reads as part of the layout. In a plain browser (fakes) the controls are left out.
 */
export function TitleBar() {
  const maximized = useMaximized();
  const inApp = isTauri();
  return (
    <div data-tauri-drag-region className="grid h-8 shrink-0 select-none grid-cols-[var(--sidebar-width)_minmax(0,1fr)]">
      <div data-tauri-drag-region className="border-r border-border" />
      <div data-tauri-drag-region className="flex justify-end">
        {inApp ? (
          <>
            <WindowButton label="Minimizar" onClick={() => void getCurrentWindow().minimize()}>
              <Minus className="size-4" strokeWidth={1.5} />
            </WindowButton>
            <WindowButton
              label={maximized ? "Restaurar" : "Maximizar"}
              onClick={() => void getCurrentWindow().toggleMaximize()}
            >
              {maximized ? (
                <Copy className="size-3.5 -scale-x-100" strokeWidth={1.5} />
              ) : (
                <Square className="size-3.5" strokeWidth={1.5} />
              )}
            </WindowButton>
            <WindowButton label="Cerrar" onClick={() => void getCurrentWindow().close()} danger>
              <X className="size-4" strokeWidth={1.5} />
            </WindowButton>
          </>
        ) : null}
      </div>
    </div>
  );
}

interface WindowButtonProps {
  readonly label: string;
  readonly onClick: () => void;
  readonly danger?: boolean;
  readonly children: ReactNode;
}

function WindowButton({ label, onClick, danger = false, children }: WindowButtonProps) {
  return (
    <button
      type="button"
      aria-label={label}
      title={label}
      onClick={onClick}
      className={cn(
        "flex h-8 w-[46px] items-center justify-center text-muted-foreground transition-colors focus-visible:ring-2 focus-visible:ring-ring/60 focus-visible:outline-none focus-visible:ring-inset",
        danger ? "hover:bg-[#c42b1c] hover:text-white" : "hover:bg-muted hover:text-foreground",
      )}
    >
      {children}
    </button>
  );
}

/** Whether the window is maximized, kept current as it is resized (snap, double click, Win+Up). */
function useMaximized(): boolean {
  const [maximized, setMaximized] = useState(false);
  useEffect(() => {
    if (!isTauri()) return;
    const window = getCurrentWindow();
    let active = true;
    const update = () =>
      void window.isMaximized().then((value) => {
        if (active) setMaximized(value);
      });
    update();
    const unlisten = window.onResized(update);
    return () => {
      active = false;
      void unlisten.then((stop) => stop());
    };
  }, []);
  return maximized;
}
