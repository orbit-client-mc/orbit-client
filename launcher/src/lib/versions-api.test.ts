import { describe, expect, it } from "vitest";
import { checkedVersions, FALLBACK_VERSIONS, LOADING_VERSIONS } from "./versions-api";

describe("the list of versions", () => {
  it("keeps only what can be played, as it came", () => {
    const answered = { versions: ["26.3", "../x", "1.8.9", "1.20.1"], isComplete: true };

    expect(checkedVersions(answered)).toEqual({ versions: ["26.3", "1.20.1"], isComplete: true });
  });

  it("does not say the list could not be read while it is still being read", () => {
    expect(LOADING_VERSIONS).toEqual({ versions: FALLBACK_VERSIONS.versions, isComplete: true });
  });

  it("falls back to the short list when the answer is not one", () => {
    for (const wrong of [null, {}, { versions: "26.3" }, { versions: [] }, { versions: [1, 2] }]) {
      expect(checkedVersions(wrong)).toEqual(FALLBACK_VERSIONS);
    }
    expect(FALLBACK_VERSIONS.isComplete).toBe(false);
  });
});
