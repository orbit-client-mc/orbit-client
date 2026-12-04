export type Write = () => Promise<void>;

export interface WriteQueue {
  /** Runs `write` as soon as nothing else is being written. A newer write for the same key replaces a waiting one. */
  push(key: string, write: Write): void;
}

/**
 * Saves changes one at a time. Dragging a slider makes many of them: only the latest of each key
 * waits, so the last value is always written and no timer can lose it. `onResult` is told after every
 * write whether something is still unsaved because its latest write failed.
 */
export function createWriteQueue(onResult: (hasUnsaved: boolean) => void): WriteQueue {
  const waiting = new Map<string, Write>();
  const unsaved = new Set<string>();
  let isWriting = false;

  async function drain(): Promise<void> {
    isWriting = true;
    for (let next = takeFirst(waiting); next !== undefined; next = takeFirst(waiting)) {
      const [key, write] = next;
      try {
        await write();
        unsaved.delete(key);
      } catch {
        // Not swallowed: it is what `onResult` reports, and the player sees it.
        unsaved.add(key);
      }
      onResult(unsaved.size > 0);
    }
    isWriting = false;
  }

  return {
    push(key, write) {
      waiting.set(key, write);
      if (!isWriting) void drain();
    },
  };
}

function takeFirst(waiting: Map<string, Write>): [string, Write] | undefined {
  const first = waiting.entries().next().value;
  if (first !== undefined) waiting.delete(first[0]);
  return first;
}
