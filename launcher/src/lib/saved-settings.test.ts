import { describe, expect, it } from "vitest";
import { MAX_MEMORY_GB, MIN_MEMORY_GB, RECOMMENDED_JVM } from "./jvm";
import { NOTHING_SAVED, startingJvm, startingTarget } from "./saved-settings";

describe("startingTarget", () => {
  it("is the 1.8.9 client until something else was picked", () => {
    expect(startingTarget(NOTHING_SAVED)).toBe("1.8.9-orbit");
    expect(startingTarget({ target: "26.1.2-vanilla" })).toBe("26.1.2-vanilla");
    expect(startingTarget({ target: "pack:1KVo5zza" })).toBe("pack:1KVo5zza");
  });
});

describe("startingJvm", () => {
  it("is the recommended settings when nothing was saved", () => {
    expect(startingJvm(NOTHING_SAVED)).toEqual(RECOMMENDED_JVM);
  });

  it("is what was saved", () => {
    const jvm = { ...RECOMMENDED_JVM, gc: "g1", memoryGb: 4 } as const;

    expect(startingJvm({ jvm })).toEqual(jvm);
  });

  it("brings a heap the slider cannot show into its range, without touching the saved object", () => {
    const huge = { ...RECOMMENDED_JVM, memoryGb: MAX_MEMORY_GB + 8 };

    expect(startingJvm({ jvm: huge }).memoryGb).toBe(MAX_MEMORY_GB);
    expect(startingJvm({ jvm: { ...huge, memoryGb: 0 } }).memoryGb).toBe(MIN_MEMORY_GB);
    expect(huge.memoryGb).toBe(MAX_MEMORY_GB + 8);
  });
});
