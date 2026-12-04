import { describe, expect, it } from "vitest";
import { memoryAdvice } from "./jvm-advice";

describe("memoryAdvice", () => {
  it("confirms the values the client was measured with", () => {
    expect(memoryAdvice("zgc", 3, true).tone).toBe("ok");
    expect(memoryAdvice("g1", 2, true).tone).toBe("ok");
  });

  it("warns when there is very little memory", () => {
    const advice = memoryAdvice("g1", 1, true);

    expect(advice.tone).toBe("warning");
    expect(advice.text).toContain("2 GB");
  });

  it("warns that a lot more memory does not usually help, and mentions the pre-reservation only when it is on", () => {
    const withPreTouch = memoryAdvice("zgc", 12, true);
    const without = memoryAdvice("zgc", 12, false);

    expect(withPreTouch.tone).toBe("warning");
    expect(withPreTouch.text).toContain("arranque");
    expect(without.tone).toBe("warning");
    expect(without.text).not.toContain("arranque");
  });

  it("says plainly that ZGC below 3 GB is unmeasured", () => {
    const advice = memoryAdvice("zgc", 2, true);

    expect(advice.tone).toBe("info");
    expect(advice.text).toContain("3 GB");
  });

  it("calls any other value custom and names the measured ones", () => {
    const advice = memoryAdvice("g1", 4, true);

    expect(advice.tone).toBe("info");
    expect(advice.text).toContain("3 GB");
    expect(advice.text).toContain("2 GB");
  });

  it("does not claim anything is measured when Java picks the collector", () => {
    const advice = memoryAdvice("default", 3, true);

    expect(advice.tone).toBe("info");
  });
});
