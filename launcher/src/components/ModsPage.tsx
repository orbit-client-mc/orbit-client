import { Loading } from "@/components/Loading";
import { type BrowseView, type Destination, type ProjectKind, showTab } from "@/lib/content";
import type { ContentApi } from "@/lib/content-api";
import type { ModLock } from "@/lib/mod-lock";
import type { ModsApi } from "@/lib/mods-api";
import type { PacksApi } from "@/lib/packs-api";
import { describeTarget, type PlayTarget } from "@/lib/targets";
import type { ModsController } from "@/hooks/use-mods";
import type { PacksController } from "@/hooks/use-packs";
import { ModsSection } from "./mods/ModsSection";
import { NoticeBar } from "./NoticeBar";
import { PageHeader } from "./PageHeader";
import { InstallProgressRow } from "./packs/InstallProgressRow";
import { PacksSection } from "./packs/PacksSection";
import { Segments } from "./Segments";

const KINDS: readonly { readonly kind: ProjectKind; readonly label: string }[] = [
  { kind: "mod", label: "Mods" },
  { kind: "modpack", label: "Modpacks" },
];

interface ModsPageProps {
  readonly api: ModsApi;
  readonly packsApi: PacksApi;
  readonly content: ContentApi;
  readonly packs: PacksController;
  /** What Play launches. */
  readonly playTarget: PlayTarget;
  /** A game is starting or running: modpacks cannot be chosen or removed. */
  readonly isGameBusy: boolean;
  /** What that game forbids in the mods of `destination`. */
  readonly modLock: ModLock;
  readonly view: BrowseView;
  readonly onViewChange: (view: BrowseView) => void;
  /** Where mods are added; `null` while the packs that may hold it are being read. */
  readonly destination: Destination | null;
  /** What `destination` has. */
  readonly mods: ModsController;
  readonly onPickTarget: (target: PlayTarget) => void;
  readonly onChoosePack: (target: PlayTarget) => void;
  readonly onInstallPack: (projectId: string, title: string, minecraft: string, versionId?: string) => void;
  readonly onPackRemoved: (id: string) => void;
}

/** Everything that comes from Modrinth: mods and modpacks. */
export function ModsPage(props: ModsPageProps) {
  const { packs, playTarget, view, onViewChange, destination } = props;
  const tab = view.tabs[view.kind];
  const onTabChange = (next: typeof tab) => onViewChange(showTab(view, view.kind, next));
  return (
    <main className="flex h-full min-h-0 flex-col gap-2 overflow-hidden px-9 pt-2.5">
      <PageHeader title="Mods">
        <div className="ml-auto">
          <Segments
            label="Qué buscar"
            value={view.kind}
            disabled={false}
            options={KINDS.map(({ kind, label }) => ({
              value: kind,
              label,
              onSelect: () => onViewChange({ ...view, kind }),
            }))}
          />
        </div>
      </PageHeader>
      <InstallProgressRow controller={packs} />
      {packs.notice !== null && (
        <NoticeBar notice={packs.notice} onDismiss={packs.dismissNotice} className="shrink-0 border-b border-border" />
      )}
      {view.kind === "modpack" ? (
        <PacksSection
          api={props.packsApi}
          content={props.content}
          controller={packs}
          playTarget={playTarget}
          isGameBusy={props.isGameBusy}
          tab={tab}
          onTabChange={onTabChange}
          onChoose={props.onChoosePack}
          onInstall={props.onInstallPack}
          onRemoved={props.onPackRemoved}
        />
      ) : destination === null ? (
        <Loading label="Leyendo tus modpacks…" />
      ) : (
        <ModsSection
          api={props.api}
          mods={props.mods}
          content={props.content}
          lock={props.modLock}
          packs={packs.packs ?? []}
          destination={destination}
          onChange={props.onPickTarget}
          playNote={
            destination.target === playTarget ? null : `Jugar abre ${describeTarget(playTarget, packs.packs)}`
          }
          tab={tab}
          onTabChange={onTabChange}
        />
      )}
    </main>
  );
}
