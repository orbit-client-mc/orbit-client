import { ArrowLeft, ScrollText } from "lucide-react";
import { useState } from "react";
import { Button } from "@/components/ui/button";
import type { GameController } from "@/hooks/use-game";
import type { PacksController } from "@/hooks/use-packs";
import type { PlayGate } from "@/lib/auth-state";
import type { BrowseTab } from "@/lib/content";
import { gameNotice } from "@/lib/readiness-summary";
import { describePackProgress } from "@/lib/packs";
import { describeTarget, type PlayTarget, targetNote } from "@/lib/targets";
import type { JvmSettings } from "@/lib/types";
import { cn } from "@/lib/utils";
import { ClientStatus } from "./ClientStatus";
import { LaunchNotice } from "./LaunchNotice";
import { LogsPanel } from "./LogsPanel";
import { NoticeBar } from "./NoticeBar";
import { OrbitMark } from "./OrbitMark";
import { OrbitSpinner } from "./OrbitSpinner";
import { PageHeader } from "./PageHeader";
import { PlayButton } from "./PlayButton";
import { TargetPicker } from "./TargetPicker";

interface PlayPageProps {
  readonly jvm: JvmSettings;
  readonly target: PlayTarget;
  readonly onChangeTarget: (target: PlayTarget) => void;
  readonly packs: PacksController;
  readonly onOpenPacks: (tab: BrowseTab) => void;
  readonly gate: PlayGate;
  readonly game: GameController;
  readonly onSignIn: () => void;
  readonly onPlay: () => void;
  readonly onOpenJavaSettings: () => void;
  /** Resolves with what to tell the player when isolation could not be prepared. */
  readonly onPrepareIsolation: () => Promise<string | null>;
}

/** The home screen: one large Play, what a launch would find, and the game's output one click away. */
export function PlayPage({
  jvm,
  target,
  onChangeTarget,
  packs,
  onOpenPacks,
  gate,
  game,
  onSignIn,
  onPlay,
  onOpenJavaSettings,
  onPrepareIsolation,
}: PlayPageProps) {
  const note = targetNote(target, game.state.readiness?.instanceDir ?? null);
  const [isShowingLogs, setShowingLogs] = useState(false);
  const { state } = game;
  const notice = gameNotice({
    readiness: state.readiness,
    readinessError: state.readinessError,
    launchError: state.launchError,
    status: state.status,
    exitDismissed: state.exitDismissed,
  });
  const noticeRow =
    notice === null ? null : (
      <LaunchNotice
        notice={notice}
        onDismiss={game.dismissNotice}
        onViewLogs={() => setShowingLogs(true)}
        onPrepareIsolation={onPrepareIsolation}
      />
    );
  const playButton = (layout: "hero" | "inline") => (
    <PlayButton
      layout={layout}
      gate={gate}
      phase={game.phase}
      download={{ needsInstall: state.readiness?.installed === false, progress: state.progress }}
      onSignIn={onSignIn}
      onPlay={onPlay}
      onStop={game.stop}
    />
  );

  if (isShowingLogs) {
    return (
      <main className="flex h-full min-h-0 flex-col overflow-hidden px-9 pt-2.5 pb-6">
        <PageHeader
          title="Registros"
          lead={
            <Button variant="ghost" size="icon" aria-label="Volver a Jugar" onClick={() => setShowingLogs(false)}>
              <ArrowLeft />
            </Button>
          }
        >
          {playButton("inline")}
        </PageHeader>
        {noticeRow}
        <div className="mt-4 min-h-0 flex-1">
          <LogsPanel lines={state.lines} phase={game.phase} instanceDir={state.readiness?.instanceDir ?? null} />
        </div>
      </main>
    );
  }

  return (
    <main className="flex h-full min-h-0 flex-col overflow-y-auto px-9 pt-2.5">
      {noticeRow}
      <section className="flex flex-1 flex-col items-center justify-center py-4 text-center">
        {/* The moon goes around the ring, as on the game's loading screen but calmly, so it does not read as
            loading. It stops while the game runs: the launcher then has no reason to redraw. */}
        <OrbitMark
          className={cn(
            "keeps-motion mb-4 size-16 shrink-0 animate-[spin_8s_linear_infinite]",
            game.phase === "running" && "[animation-play-state:paused]",
          )}
        />
        <h1 className="text-2xl font-semibold tracking-tight">Orbit client</h1>
        <p className="mt-1.5 max-w-md truncate text-sm text-muted-foreground">
          {describeTarget(target, packs.packs)}
        </p>
        <div className="mt-6">
          <TargetPicker
            target={target}
            packs={packs.packs}
            disabled={game.phase !== "idle"}
            onChange={onChangeTarget}
            onOpenPacks={onOpenPacks}
          />
        </div>
        <PackActivity packs={packs} onOpen={() => onOpenPacks("search")} />
        {note !== null && (
          <p className="mt-3 max-w-md text-center text-xs break-all text-muted-foreground select-text">{note}</p>
        )}
        <div className="mt-6">{playButton("hero")}</div>
      </section>
      <ClientStatus
        jvm={jvm}
        readiness={state.readiness}
        readinessError={state.readinessError}
        onOpenJavaSettings={onOpenJavaSettings}
        action={
          <Button variant="ghost" size="sm" onClick={() => setShowingLogs(true)}>
            <ScrollText aria-hidden />
            Ver registros
          </Button>
        }
      />
    </main>
  );
}

/** A modpack being installed, or how that ended, so it is not lost on leaving the Mods screen. */
function PackActivity({ packs, onOpen }: { readonly packs: PacksController; readonly onOpen: () => void }) {
  const { installing, notice } = packs;
  if (installing !== null) {
    return (
      <button
        type="button"
        onClick={onOpen}
        className="mt-3 flex max-w-md items-center gap-2 rounded-md px-2 text-xs text-muted-foreground transition-colors outline-none hover:text-foreground focus-visible:ring-2 focus-visible:ring-ring/60"
      >
        <OrbitSpinner />
        <span className="truncate">
          {installing.title}: {describePackProgress(installing.progress)}
        </span>
      </button>
    );
  }
  if (notice === null) return null;
  return <NoticeBar notice={notice} onDismiss={packs.dismissNotice} className="mt-2 max-w-md text-left text-xs" />;
}
