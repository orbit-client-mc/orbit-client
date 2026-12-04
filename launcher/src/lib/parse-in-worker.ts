import type { Root } from "hast";

/** Real pages take milliseconds; the rest of this is for a worker that is still starting. */
export const PARSE_DEADLINE_MS = 5000;

export type ParserWorker = Pick<Worker, "onmessage" | "onerror" | "postMessage" | "terminate">;

/**
 * Parses `body` in a worker of its own and calls `onDone` once: with the tree, or with `null` when
 * the worker fails or runs out of time. Returns how to stop waiting, which also ends the worker.
 */
export function parseWithDeadline(
  body: string,
  createWorker: () => ParserWorker,
  onDone: (tree: Root | null) => void,
  deadlineMs: number = PARSE_DEADLINE_MS,
): () => void {
  let worker: ParserWorker | null = null;
  let timer: ReturnType<typeof setTimeout> | undefined;
  let isOver = false;
  const stop = () => {
    isOver = true;
    clearTimeout(timer);
    worker?.terminate();
  };
  const finish = (tree: Root | null) => {
    if (isOver) return;
    stop();
    onDone(tree);
  };
  try {
    worker = createWorker();
    worker.onmessage = (event: MessageEvent<Root | null>) => finish(event.data);
    worker.onerror = () => finish(null);
    timer = setTimeout(() => finish(null), deadlineMs);
    worker.postMessage(body);
  } catch (error) {
    console.error("the description parser could not start", error);
    finish(null);
  }
  return stop;
}
