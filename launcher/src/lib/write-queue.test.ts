import { describe, expect, it } from "vitest";
import { createWriteQueue } from "./write-queue";

/** Writes that stay pending until the test ends them, recording the order in which they started. */
function manualWrites() {
  const started: string[] = [];
  const pending: { resolve: () => void; reject: (error: unknown) => void }[] = [];
  const write = (label: string) => () => {
    started.push(label);
    return new Promise<void>((resolve, reject) => pending.push({ resolve, reject }));
  };
  const end = async (error?: unknown) => {
    const next = pending.shift();
    if (!next) throw new Error("no write is pending");
    if (error === undefined) next.resolve();
    else next.reject(error);
    await new Promise((resolve) => setTimeout(resolve, 0));
  };
  return { started, write, end };
}

describe("createWriteQueue", () => {
  it("starts a write at once and keeps one in flight at a time", async () => {
    const { started, write, end } = manualWrites();
    const queue = createWriteQueue(() => undefined);

    queue.push("a", write("a1"));
    queue.push("b", write("b1"));
    expect(started).toEqual(["a1"]);

    await end();
    expect(started).toEqual(["a1", "b1"]);
  });

  it("writes only the latest value of what changed while it was busy, and never loses it", async () => {
    const { started, write, end } = manualWrites();
    const queue = createWriteQueue(() => undefined);

    queue.push("main", write("3"));
    queue.push("main", write("4"));
    queue.push("main", write("5"));
    queue.push("main", write("6"));
    await end();
    await end();

    expect(started).toEqual(["3", "6"]);
  });

  it("reports a failure until that same thing is written", async () => {
    const { write, end } = manualWrites();
    const failures: boolean[] = [];
    const queue = createWriteQueue((hasUnsaved) => failures.push(hasUnsaved));

    queue.push("a", write("a1"));
    await end(new Error("disk full"));
    queue.push("b", write("b1"));
    await end();
    expect(failures[failures.length - 1]).toBe(true);

    queue.push("a", write("a2"));
    await end();
    expect(failures[failures.length - 1]).toBe(false);
  });

  it("carries on after a write that fails, also one that throws before returning", async () => {
    const { started, write, end } = manualWrites();
    const failures: boolean[] = [];
    const queue = createWriteQueue((hasUnsaved) => failures.push(hasUnsaved));

    queue.push("a", () => {
      throw new Error("no backend");
    });
    queue.push("b", write("b1"));
    await new Promise((resolve) => setTimeout(resolve, 0));
    await end();

    expect(started).toEqual(["b1"]);
    expect(failures[failures.length - 1]).toBe(true);
  });
});
