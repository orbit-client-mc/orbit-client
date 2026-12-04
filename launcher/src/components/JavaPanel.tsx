import { TriangleAlert } from "lucide-react";
import type { JvmSettings } from "@/lib/types";
import { CollectorControl } from "./java/CollectorControl";
import { ExtraArgsEditor } from "./java/ExtraArgsEditor";
import { MemoryControl } from "./java/MemoryControl";
import { ResetBlock } from "./java/ResetBlock";
import { ResolvedArgs } from "./java/ResolvedArgs";
import { TuningControls } from "./java/TuningControls";
import { TwoColumns } from "./TwoColumns";

interface JavaPanelProps {
  readonly settings: JvmSettings;
  readonly onChange: (change: Partial<JvmSettings>) => void;
  readonly onReset: () => void;
  /** Set when the settings are not being kept. */
  readonly saveNotice: string | null;
}

/** Every Java setting, each explained, ending in the exact command line they produce. */
export function JavaPanel({ settings, onChange, onReset, saveNotice }: JavaPanelProps) {
  return (
    <TwoColumns
      main={
        <>
          {saveNotice === null ? null : (
            <p role="alert" className="flex items-start gap-2 text-sm text-warning">
              <TriangleAlert className="mt-0.5 size-4 shrink-0" aria-hidden />
              {saveNotice}
            </p>
          )}
          <MemoryControl settings={settings} onChange={onChange} />
          <CollectorControl settings={settings} onChange={onChange} />
          <TuningControls settings={settings} onChange={onChange} />
          <ExtraArgsEditor settings={settings} onChange={onChange} />
          <ResolvedArgs settings={settings} />
        </>
      }
      aside={<ResetBlock settings={settings} onReset={onReset} />}
    />
  );
}
