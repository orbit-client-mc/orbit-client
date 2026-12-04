import { CircleAlert, TriangleAlert } from "lucide-react";
import { Textarea } from "@/components/ui/textarea";
import { EXTRA_ARGS_INTRO } from "@/data/jvm-docs";
import { type ArgIssue, parseExtraArgs } from "@/lib/extra-args";
import type { JvmSettings } from "@/lib/types";
import { cn } from "@/lib/utils";
import { GroupHeading } from "./GroupHeading";

interface ExtraArgsEditorProps {
  readonly settings: JvmSettings;
  readonly onChange: (change: Partial<JvmSettings>) => void;
}

export function ExtraArgsEditor({ settings, onChange }: ExtraArgsEditorProps) {
  const { issues } = parseExtraArgs(settings.extraArgs, settings.gc);
  const hasError = issues.some((issue) => issue.severity === "error");
  return (
    <section aria-labelledby="java-extra">
      <GroupHeading id="java-extra">Argumentos extra</GroupHeading>
      <div className="border-t border-border py-[13px]">
        <p className="max-w-[60ch] text-sm text-muted-foreground">{EXTRA_ARGS_INTRO}</p>
        <Textarea
          value={settings.extraArgs}
          onChange={(event) => onChange({ extraArgs: event.target.value })}
          placeholder={"-Xss2M\n-Dpvpclient.shaderpack=mi-pack.zip"}
          aria-label="Argumentos extra de la JVM"
          aria-invalid={hasError}
          aria-describedby={issues.length > 0 ? "java-extra-issues" : undefined}
          spellCheck={false}
          rows={4}
          className="mt-3 min-h-24 rounded-[10px] font-mono text-[13px]"
        />
        {issues.length > 0 ? (
          <ul id="java-extra-issues" className="mt-3 space-y-2" aria-live="polite">
            {issues.map((issue, index) => (
              <IssueRow key={`${issue.arg ?? "text"}-${index}`} issue={issue} />
            ))}
          </ul>
        ) : null}
      </div>
    </section>
  );
}

function IssueRow({ issue }: { readonly issue: ArgIssue }) {
  const isError = issue.severity === "error";
  const Icon = isError ? CircleAlert : TriangleAlert;
  return (
    <li className={cn("flex items-start gap-2 text-sm", isError ? "text-destructive" : "text-warning")}>
      <Icon className="mt-0.5 size-4 shrink-0" aria-hidden />
      <span>
        <span className="font-medium">{isError ? "Error: " : "Aviso: "}</span>
        {issue.message}
      </span>
    </li>
  );
}
