import { createContext, useContext, useEffect, useState } from "react";
import { FALLBACK_VERSIONS, type GameVersions, LOADING_VERSIONS, type VersionsApi } from "@/lib/versions-api";

/** The list is wanted deep in several screens, so it travels as a context. */
export const GameVersionsContext = createContext<GameVersions>(FALLBACK_VERSIONS);

export function useGameVersions(): GameVersions {
  return useContext(GameVersionsContext);
}

/** Read once. Until it arrives, and if it never does, the short list. */
export function useLoadedGameVersions(api: VersionsApi): GameVersions {
  const [loaded, setLoaded] = useState(LOADING_VERSIONS);
  useEffect(() => {
    let isWanted = true;
    void api.list().then(
      (versions) => {
        if (isWanted) setLoaded(versions);
      },
      (error: unknown) => {
        console.error("could not read the list of versions", error);
        if (isWanted) setLoaded(FALLBACK_VERSIONS);
      },
    );
    return () => {
      isWanted = false;
    };
  }, [api]);
  return loaded;
}
