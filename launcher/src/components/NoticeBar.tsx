import { X } from "lucide-react";
import { Button } from "@/components/ui/button";
import type { Notice } from "@/hooks/use-mods";
import { cn } from "@/lib/utils";

interface NoticeBarProps {
  readonly notice: Notice;
  readonly onDismiss: () => void;
  readonly className?: string;
}

/** How the last change ended, closable. */
export function NoticeBar({ notice, onDismiss, className }: NoticeBarProps) {
  return (
    <div role="status" className={cn("flex items-start gap-3 py-2 text-sm", className)}>
      <p className={cn("min-w-0 flex-1 break-words select-text", notice.tone === "error" && "text-destructive")}>
        {notice.text}
      </p>
      <Button variant="ghost" size="icon-xs" aria-label="Cerrar aviso" onClick={onDismiss}>
        <X aria-hidden />
      </Button>
    </div>
  );
}
