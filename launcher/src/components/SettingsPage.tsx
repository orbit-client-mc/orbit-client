import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import type { ImportController } from "@/hooks/use-import";
import type { GamePhase } from "@/lib/game-state";
import type { IsolationStatus } from "@/lib/isolation";
import type { JvmSettings } from "@/lib/types";
import { ImportPanel } from "./ImportPanel";
import { JavaPanel } from "./JavaPanel";
import { PageHeader } from "./PageHeader";
import { SecurityPanel } from "./SecurityPanel";

export type SettingsTab = "java" | "security" | "import";

interface SettingsPageProps {
  readonly tab: SettingsTab;
  readonly onTabChange: (tab: SettingsTab) => void;
  readonly jvm: JvmSettings;
  readonly onChangeJvm: (change: Partial<JvmSettings>) => void;
  readonly onResetJvm: () => void;
  readonly saveNotice: string | null;
  readonly importer: ImportController;
  readonly phase: GamePhase;
  readonly isolateGame: boolean;
  readonly onChangeIsolation: (enabled: boolean) => Promise<string | null>;
  readonly loadIsolationStatus: () => Promise<IsolationStatus>;
}

export function SettingsPage({
  tab,
  onTabChange,
  jvm,
  onChangeJvm,
  onResetJvm,
  saveNotice,
  importer,
  phase,
  isolateGame,
  onChangeIsolation,
  loadIsolationStatus,
}: SettingsPageProps) {
  return (
    <main className="flex h-full min-h-0 flex-col overflow-hidden px-9 pt-2.5">
      <PageHeader title="Ajustes" />
      <Tabs
        value={tab}
        onValueChange={(next) => onTabChange(next as SettingsTab)}
        className="mt-[22px] min-h-0 flex-1 gap-2"
      >
        <div className="flex items-center gap-4">
          <TabsList className="group-data-horizontal/tabs:h-10 rounded-[10px] border border-border p-1">
            <TabsTrigger value="java" className="rounded-[7px] px-4">
              Java
            </TabsTrigger>
            <TabsTrigger value="security" className="rounded-[7px] px-4">
              Seguridad
            </TabsTrigger>
            <TabsTrigger value="import" className="rounded-[7px] px-4">
              Importar
            </TabsTrigger>
          </TabsList>
        </div>

        <TabsContent value="java" className="min-h-0 overflow-y-auto pb-8">
          <JavaPanel settings={jvm} onChange={onChangeJvm} onReset={onResetJvm} saveNotice={saveNotice} />
        </TabsContent>
        <TabsContent value="security" className="min-h-0 overflow-y-auto pb-8">
          <SecurityPanel
            isolateGame={isolateGame}
            onChangeIsolation={onChangeIsolation}
            loadIsolationStatus={loadIsolationStatus}
          />
        </TabsContent>
        <TabsContent value="import" className="min-h-0 overflow-y-auto pb-8">
          <ImportPanel importer={importer} phase={phase} />
        </TabsContent>
      </Tabs>
    </main>
  );
}
