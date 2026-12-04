import { useCallback, useEffect, useState } from "react";

const COPIED_FOR_MS = 1800;

/** Copies text to the clipboard and reports `copied` for a moment, so a button can confirm it. */
export function useCopy(): { copied: boolean; copy: (text: string) => Promise<void> } {
  const [copied, setCopied] = useState(false);

  useEffect(() => {
    if (!copied) return;
    const timer = window.setTimeout(() => setCopied(false), COPIED_FOR_MS);
    return () => window.clearTimeout(timer);
  }, [copied]);

  const copy = useCallback(async (text: string) => {
    try {
      await navigator.clipboard.writeText(text);
      setCopied(true);
    } catch {
      // The clipboard can be unavailable (permissions); the text stays on screen to copy by hand.
      setCopied(false);
    }
  }, []);

  return { copied, copy };
}
