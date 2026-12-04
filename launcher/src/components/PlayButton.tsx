import { OrbitSpinner } from "@/components/OrbitSpinner";
import { Button } from "@/components/ui/button";
import type { PlayGate } from "@/lib/auth-state";
import type { GamePhase } from "@/lib/game-state";
import { type DownloadView, playButtonView } from "@/lib/play-button";
import { cn } from "@/lib/utils";

interface PlayButtonProps {
  /** "hero" is the large, centred one of the home screen; "inline" ends a header row. */
  readonly layout: "hero" | "inline";
  readonly gate: PlayGate;
  readonly phase: GamePhase;
  readonly download: DownloadView;
  readonly onSignIn: () => void;
  readonly onPlay: () => void;
  readonly onStop: () => void;
}

/**
 * The hint sits under the hero button, in a space kept for it, and beside the inline one, so that neither
 * layout moves between states.
 */
export function PlayButton({ layout, gate, phase, download, onSignIn, onPlay, onStop }: PlayButtonProps) {
  const view = playButtonView(gate, phase, download);
  const hintId = "play-hint";
  const onClick = { signIn: onSignIn, play: onPlay, stop: onStop, none: undefined }[view.action];
  const isHero = layout === "hero";
  const hint =
    view.hint !== undefined ? (
      <p
        id={hintId}
        title={view.hint}
        className={cn("line-clamp-2 text-xs text-muted-foreground", isHero ? "max-w-[320px]" : "max-w-[220px] text-right")}
      >
        {view.hint}
      </p>
    ) : null;
  return (
    <div className={cn("flex items-center", isHero ? "flex-col gap-3" : "ml-auto gap-4")}>
      {isHero ? null : hint}
      <Button
        variant={view.action === "stop" ? "outline" : "default"}
        disabled={view.disabled}
        onClick={onClick}
        aria-describedby={view.hint !== undefined ? hintId : undefined}
        className={cn(
          "shrink-0 rounded-[10px] font-semibold tracking-[0.04em]",
          isHero ? "h-14 min-w-[280px] px-12 text-lg" : "h-12 px-11 text-base",
        )}
      >
        {phase === "starting" ? <OrbitSpinner tone="light" className="size-[18px]" /> : null}
        {view.label}
      </Button>
      {isHero ? <div className="min-h-8">{hint}</div> : null}
    </div>
  );
}
