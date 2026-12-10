import { useEffect, useRef, useState } from "react";
import { AccountMenu } from "@/components/auth/AccountMenu";
import { LoginDialog } from "@/components/auth/LoginDialog";
import { ModsPage } from "@/components/ModsPage";
import { NewsPage } from "@/components/NewsPage";
import { PlayPage } from "@/components/PlayPage";
import { SettingsPage, type SettingsTab } from "@/components/SettingsPage";
import { type PageId, Sidebar } from "@/components/Sidebar";
import { TitleBar } from "@/components/TitleBar";
import { TooltipProvider } from "@/components/ui/tooltip";
import { UpdateNotice } from "@/components/UpdateNotice";
import { useAuth } from "@/hooks/use-auth";
import { useGame } from "@/hooks/use-game";
import { GameVersionsContext, useLoadedGameVersions } from "@/hooks/use-game-versions";
import { useImport } from "@/hooks/use-import";
import { useLauncherUpdate } from "@/hooks/use-launcher-update";
import { useMods } from "@/hooks/use-mods";
import { usePacks } from "@/hooks/use-packs";
import { useSettings } from "@/hooks/use-settings";
import type { AuthApi } from "@/lib/auth-api";
import { type BrowseTab, type BrowseView, INITIAL_BROWSE_VIEW, pickDestination, showTab } from "@/lib/content";
import type { ContentApi } from "@/lib/content-api";
import type { GameApi } from "@/lib/game-api";
import type { ImportApi } from "@/lib/import-api";
import { RECOMMENDED_JVM } from "@/lib/jvm";
import { modLock } from "@/lib/mod-lock";
import type { ModsApi } from "@/lib/mods-api";
import type { PacksApi } from "@/lib/packs-api";
import type { LoadedSettings, SettingsApi } from "@/lib/settings-api";
import { DEFAULT_TARGET, packIdOf, packTarget, type PlayTarget } from "@/lib/targets";
import type { UpdateApi } from "@/lib/update-api";
import type { VersionsApi } from "@/lib/versions-api";

interface AppProps {
  readonly authApi: AuthApi;
  readonly contentApi: ContentApi;
  readonly gameApi: GameApi;
  readonly importApi: ImportApi;
  readonly modsApi: ModsApi;
  readonly packsApi: PacksApi;
  readonly settingsApi: SettingsApi;
  readonly updateApi: UpdateApi;
  readonly versionsApi: VersionsApi;
  /** The saved settings, read before the first screen. */
  readonly savedSettings: LoadedSettings;
}

function App(props: AppProps) {
  const { authApi, contentApi, gameApi, importApi, modsApi, packsApi, settingsApi, updateApi, savedSettings } = props;
  const newerLauncher = useLauncherUpdate(updateApi);
  const gameVersions = useLoadedGameVersions(props.versionsApi);
  const auth = useAuth(authApi);
  const importer = useImport(importApi);
  const settings = useSettings(settingsApi, savedSettings);
  const game = useGame(gameApi, settings.target);
  const packs = usePacks(packsApi);
  // What the Mods screen shows, and where it adds mods when that is not what Play launches.
  const [browse, setBrowse] = useState<BrowseView>(INITIAL_BROWSE_VIEW);
  const [modsTarget, setModsTarget] = useState<PlayTarget | null>(null);
  const [page, setPage] = useState<PageId>("play");
  const [settingsTab, setSettingsTab] = useState<SettingsTab>("java");
  const destination = pickDestination(modsTarget, settings.target, packs.packs);
  // `null` unless mods are on screen: coming back to them reads the folder again.
  const shownDestination = page === "mods" && browse.kind === "mod" ? (destination?.target ?? null) : null;
  // Kept here, so that leaving the screen during a change does not lose how it ended.
  const mods = useMods(modsApi, shownDestination);
  // What the window shows now, for what ends long after it was asked for.
  const current = useRef({ target: settings.target, phase: game.phase, shownDestination });
  useEffect(() => {
    current.current = { target: settings.target, phase: game.phase, shownDestination };
  });

  /** Starts the game with the selected account. The backend validates everything again and fetches the session itself. */
  function play() {
    if (auth.gate.kind !== "ready") return;
    void game.launch(auth.gate.account.uuid, settings.jvm).then((failure) => {
      // A revoked login is flagged by the backend; re-read the accounts so the button says so.
      if (failure?.kind === "session") auth.refresh();
    });
  }

  /** A finished install becomes what is played, unless the player has moved on meanwhile. */
  function installPack(projectId: string, title: string, minecraft: string, versionId?: string) {
    const asked = current.current.target;
    void packs.install(projectId, title, minecraft, versionId).then((pack) => {
      const { target, phase, shownDestination: shown } = current.current;
      if (pack === null || target !== asked || phase !== "idle") return;
      // Where mods are going does not move while the player is looking at it.
      if (shown !== null) setModsTarget((picked) => picked ?? shown);
      changeTarget(packTarget(pack.id));
    });
  }

  function forgetPack(id: string) {
    if (packIdOf(current.current.target) === id) changeTarget(DEFAULT_TARGET);
  }

  async function changeIsolation(enabled: boolean) {
    const failure = await settings.changeIsolation(enabled);
    if (failure === null) game.isolationChanged();
    return failure;
  }

  function changeTarget(target: PlayTarget) {
    // A notice about the last launch is about what was played then.
    game.dismissNotice();
    settings.changeTarget(target);
  }

  function openPacks(tab: BrowseTab) {
    setBrowse((view) => showTab(view, "modpack", tab));
    setPage("mods");
  }

  function openJavaSettings() {
    setSettingsTab("java");
    setPage("settings");
  }

  return (
    <GameVersionsContext value={gameVersions}>
      <TooltipProvider>
        <div className="flex h-full flex-col">
          <TitleBar />
          <div className="grid min-h-0 flex-1 grid-cols-[var(--sidebar-width)_minmax(0,1fr)]">
            <Sidebar
              page={page}
              onNavigate={setPage}
              notice={
                newerLauncher === null ? null : (
                  <UpdateNotice
                    version={newerLauncher}
                    isGameOpen={game.phase !== "idle"}
                    onUpdate={updateApi.install}
                    onDownload={() => {
                      updateApi.openDownload().catch((error: unknown) => {
                        console.error("could not open the release page", error);
                      });
                    }}
                  />
                )
              }
              footer={
                <AccountMenu
                  state={auth.state}
                  account={auth.account}
                  onSelect={auth.select}
                  onRemove={auth.remove}
                  onAdd={auth.startLogin}
                />
              }
            />
            {page === "play" ? (
              <PlayPage
                jvm={settings.jvm}
                target={settings.target}
                onChangeTarget={changeTarget}
                packs={packs}
                onOpenPacks={openPacks}
                gate={auth.gate}
                game={game}
                onSignIn={auth.startLogin}
                onPlay={play}
                onOpenJavaSettings={openJavaSettings}
                onPrepareIsolation={() => changeIsolation(true)}
              />
            ) : null}
            {page === "mods" ? (
              <ModsPage
                api={modsApi}
                packsApi={packsApi}
                content={contentApi}
                packs={packs}
                playTarget={settings.target}
                isGameBusy={game.phase !== "idle"}
                // What is played cannot change while a game is open, so it names the open one.
                modLock={modLock(game.phase, destination?.target === settings.target)}
                view={browse}
                onViewChange={setBrowse}
                destination={destination}
                mods={mods}
                onPickTarget={setModsTarget}
                onChoosePack={changeTarget}
                onInstallPack={installPack}
                onPackRemoved={forgetPack}
              />
            ) : null}
            {page === "news" ? <NewsPage /> : null}
            {page === "settings" ? (
              <SettingsPage
                tab={settingsTab}
                onTabChange={setSettingsTab}
                jvm={settings.jvm}
                onChangeJvm={settings.changeJvm}
                onResetJvm={() => settings.changeJvm(RECOMMENDED_JVM)}
                saveNotice={settings.notice}
                importer={importer}
                phase={game.phase}
                isolateGame={settings.isolateGame}
                onChangeIsolation={changeIsolation}
                loadIsolationStatus={settingsApi.isolationStatus}
              />
            ) : null}
          </div>
        </div>
        <LoginDialog
          login={auth.state.login}
          onCancel={auth.cancelLogin}
          onClose={auth.closeLoginError}
          onRetry={auth.startLogin}
          onOpenLink={authApi.openLink}
        />
      </TooltipProvider>
    </GameVersionsContext>
  );
}

export default App;
