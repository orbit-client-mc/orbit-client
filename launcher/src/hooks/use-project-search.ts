import { useCallback, useEffect, useState } from "react";
import { createLatest, mergePages, type SearchPage } from "@/lib/mods";

/** Long enough that typing does not send a request per letter. */
const SEARCH_DELAY_MS = 300;

export interface ProjectSearch {
  readonly query: string;
  setQuery(query: string): void;
  readonly results: SearchPage | null;
  readonly searching: boolean;
  readonly searchError: string | null;
  loadMore(): void;
}

/** A page of results, with what searched for it and the words it searched. */
interface Answer<Find> {
  readonly find: Find;
  readonly query: string;
  readonly page: SearchPage;
}

/**
 * A Modrinth search as the player types, a page at a time. `find` and `describe` must keep their
 * identity while what they search stays the same: a new `find` searches again.
 */
export function useProjectSearch(
  find: (query: string, offset: number) => Promise<SearchPage>,
  describe: (error: unknown) => string,
): ProjectSearch {
  const [query, setQuery] = useState("");
  // Each is kept with what searched for it: neither results nor a failure for another Minecraft
  // are ever shown as these. The results keep their words too, so that more of them are the same search.
  const [answer, setAnswer] = useState<Answer<typeof find> | null>(null);
  const shownAnswer = answer?.find === find ? answer : null;
  const results = shownAnswer?.page ?? null;
  const [searching, setSearching] = useState(true);
  const [failure, setFailure] = useState<{ readonly find: typeof find; readonly text: string } | null>(null);
  const searchError = failure?.find === find ? failure.text : null;
  const [nextRequest] = useState(createLatest);

  const search = useCallback(
    (text: string, shown: SearchPage | null) => {
      const isLatest = nextRequest();
      const offset = shown === null ? 0 : shown.hits.length;
      setSearching(true);
      setFailure(null);
      find(text, offset).then(
        (page) => {
          if (!isLatest()) return;
          setAnswer({ find, query: text, page: shown === null ? page : mergePages(shown, page) });
          setSearching(false);
        },
        (error: unknown) => {
          if (!isLatest()) return;
          setFailure({ find, text: describe(error) });
          setSearching(false);
        },
      );
    },
    [find, describe, nextRequest],
  );

  useEffect(() => {
    const timer = setTimeout(() => search(query, null), SEARCH_DELAY_MS);
    return () => clearTimeout(timer);
  }, [query, search]);

  return {
    query,
    setQuery,
    results,
    // Also while a new search waits for the typing to pause.
    searching: searching || (results === null && searchError === null),
    searchError,
    loadMore: () => {
      if (shownAnswer !== null && !searching) search(shownAnswer.query, shownAnswer.page);
    },
  };
}
