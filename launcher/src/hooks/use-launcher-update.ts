import { useEffect, useState } from "react";
import type { UpdateApi } from "@/lib/update-api";

/** The version of a newer launcher, asked once when the window opens; `null` until then or if none. */
export function useLauncherUpdate(api: UpdateApi): string | null {
  const [newer, setNewer] = useState<string | null>(null);
  useEffect(() => {
    let isCurrent = true;
    api.check().then(
      (version) => {
        if (isCurrent) setNewer(version);
      },
      // Not knowing about a newer launcher is no reason to say anything.
      () => undefined,
    );
    return () => {
      isCurrent = false;
    };
  }, [api]);
  return newer;
}
