import { useCallback, useEffect, useState } from "react";
import type { ProjectPage, ProjectVersion } from "@/lib/content";
import type { ContentApi } from "@/lib/content-api";
import { describeModsError } from "@/lib/mods";

export interface Loaded<T> {
  /** `null` while it is on its way, or when it failed. */
  readonly value: T | null;
  readonly error: string | null;
  retry(): void;
}

export interface ProjectData {
  readonly page: Loaded<ProjectPage>;
  readonly versions: Loaded<readonly ProjectVersion[]>;
}

/** One request at a time. `read` must keep its identity while what it reads stays the same. */
function useLoaded<T>(read: () => Promise<T>): Loaded<T> {
  const [attempt, setAttempt] = useState(0);
  const [answer, setAnswer] = useState<{
    readonly read: () => Promise<T>;
    readonly value: T | null;
    readonly error: string | null;
  } | null>(null);

  useEffect(() => {
    let isActive = true;
    setAnswer(null);
    read().then(
      (value) => isActive && setAnswer({ read, value, error: null }),
      (error: unknown) => isActive && setAnswer({ read, value: null, error: describeModsError(error) }),
    );
    return () => {
      isActive = false;
    };
  }, [read, attempt]);

  // An answer about something else is never shown for this.
  const current = answer?.read === read ? answer : null;
  return {
    value: current?.value ?? null,
    error: current?.error ?? null,
    retry: () => setAttempt((count) => count + 1),
  };
}

/** The page and the versions arrive apart: whichever is first is shown first. */
export function useProject(api: ContentApi, projectId: string): ProjectData {
  const readPage = useCallback(() => api.page(projectId), [api, projectId]);
  const readVersions = useCallback(() => api.versions(projectId), [api, projectId]);
  return { page: useLoaded(readPage), versions: useLoaded(readVersions) };
}
