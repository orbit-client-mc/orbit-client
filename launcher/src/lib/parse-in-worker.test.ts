import { afterEach, beforeEach, describe, expect, test, vi } from "vitest";
import { type ParserWorker, parseWithDeadline } from "./parse-in-worker";

function fakeWorker(): ParserWorker {
  return { onmessage: null, onerror: null, postMessage: vi.fn(), terminate: vi.fn() };
}

const tree = { type: "root" as const, children: [] };
const answer = (worker: ParserWorker, data: unknown) => worker.onmessage?.call(worker as never, { data } as never);

describe("parsing a description away from the window", () => {
  beforeEach(() => void vi.useFakeTimers());
  afterEach(() => void vi.useRealTimers());

  test("hands back what the worker made of it, and ends the worker", () => {
    const worker = fakeWorker();
    const done = vi.fn();

    parseWithDeadline("hola", () => worker, done, 1000);
    answer(worker, tree);
    vi.advanceTimersByTime(5000);

    expect(worker.postMessage).toHaveBeenCalledWith("hola");
    expect(done.mock.calls).toEqual([[tree]]);
    expect(worker.terminate).toHaveBeenCalled();
  });

  test("gives up on one that takes too long", () => {
    const worker = fakeWorker();
    const done = vi.fn();

    parseWithDeadline("lento", () => worker, done, 1000);
    vi.advanceTimersByTime(999);
    expect(done).not.toHaveBeenCalled();
    vi.advanceTimersByTime(1);

    expect(done.mock.calls).toEqual([[null]]);
    expect(worker.terminate).toHaveBeenCalled();
  });

  test("gives up on one that dies or cannot start", () => {
    const worker = fakeWorker();
    const done = vi.fn();
    parseWithDeadline("x", () => worker, done, 1000);
    worker.onerror?.call(worker as never, {} as never);
    parseWithDeadline(
      "x",
      () => {
        throw new Error("no workers here");
      },
      done,
      1000,
    );

    expect(done.mock.calls).toEqual([[null], [null]]);
  });

  test("says nothing once nobody is waiting", () => {
    const worker = fakeWorker();
    const done = vi.fn();

    const cancel = parseWithDeadline("x", () => worker, done, 1000);
    cancel();
    answer(worker, tree);
    vi.advanceTimersByTime(5000);

    expect(done).not.toHaveBeenCalled();
    expect(worker.terminate).toHaveBeenCalled();
  });
});
