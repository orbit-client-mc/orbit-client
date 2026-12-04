import { describe, expect, it } from "vitest";
import { GC_LABEL, isRecommended, jvmArgs, RECOMMENDED_JVM, resolveJvmArgs } from "./jvm";
import type { JvmSettings } from "./types";

const zgc: JvmSettings = RECOMMENDED_JVM;
const g1: JvmSettings = { ...RECOMMENDED_JVM, gc: "g1", memoryGb: 2 };

describe("jvmArgs", () => {
  it("fixes the heap so -Xms equals -Xmx", () => {
    const args = jvmArgs(zgc);

    expect(args).toContain("-Xms3G");
    expect(args).toContain("-Xmx3G");
  });

  it("uses generational ZGC for the zgc preset and no G1 flags", () => {
    const args = jvmArgs(zgc);

    expect(args).toContain("-XX:+UseZGC");
    expect(args).toContain("-XX:+ZGenerational");
    expect(args.some((arg) => arg.includes("G1"))).toBe(false);
  });

  it("uses the tuned G1 flags for the g1 preset and no ZGC flags", () => {
    const args = jvmArgs(g1);

    expect(args).toEqual(
      expect.arrayContaining([
        "-XX:+UseG1GC",
        "-XX:MaxGCPauseMillis=15",
        "-XX:G1HeapRegionSize=4M",
        "-XX:+ParallelRefProcEnabled",
      ]),
    );
    expect(args.some((arg) => arg.includes("ZGC") || arg.includes("ZGenerational"))).toBe(false);
  });

  it("adds no collector flags when Java is left to choose", () => {
    const args = jvmArgs({ ...zgc, gc: "default" });

    expect(args.some((arg) => arg.startsWith("-XX:+Use") || arg.includes("G1") || arg.includes("ZGen"))).toBe(false);
  });

  it("always passes the DNS export first, as the client requires", () => {
    const first = "--add-exports=jdk.naming.dns/com.sun.jndi.dns=ALL-UNNAMED";

    expect(jvmArgs(zgc)[0]).toBe(first);
    expect(jvmArgs(g1)[0]).toBe(first);
    expect(jvmArgs({ ...zgc, alwaysPreTouch: false, disableExplicitGc: false, bigCodeCache: false })[0]).toBe(first);
  });

  it("carries the performance flags only while they are switched on", () => {
    const all = jvmArgs(zgc);
    const none = jvmArgs({ ...zgc, alwaysPreTouch: false, disableExplicitGc: false, bigCodeCache: false });

    expect(all).toEqual(
      expect.arrayContaining(["-XX:+AlwaysPreTouch", "-XX:+DisableExplicitGC", "-XX:ReservedCodeCacheSize=512m"]),
    );
    expect(none).not.toContain("-XX:+AlwaysPreTouch");
    expect(none).not.toContain("-XX:+DisableExplicitGC");
    expect(none).not.toContain("-XX:ReservedCodeCacheSize=512m");
  });

  it("matches the dev run's flag order for the recommended profile", () => {
    expect(jvmArgs(zgc)).toEqual([
      "--add-exports=jdk.naming.dns/com.sun.jndi.dns=ALL-UNNAMED",
      "-Xms3G",
      "-Xmx3G",
      "-XX:+AlwaysPreTouch",
      "-XX:+DisableExplicitGC",
      "-XX:ReservedCodeCacheSize=512m",
      "-XX:+UseZGC",
      "-XX:+ZGenerational",
    ]);
  });

  it("appends the player's own arguments last", () => {
    const args = jvmArgs({ ...zgc, extraArgs: "-Xss2M\n-Dfile.encoding=UTF-8" });

    expect(args.slice(-2)).toEqual(["-Xss2M", "-Dfile.encoding=UTF-8"]);
  });

  it("never includes an argument the launcher refuses, even in a preview or a copied line", () => {
    const args = jvmArgs({ ...zgc, extraArgs: "-Xss2M -javaagent:evil.jar -cp x" });

    expect(args.join(" ")).not.toMatch(/javaagent|-cp|-Xss2M/);
    expect(args.slice(-2)).toEqual(["-XX:+UseZGC", "-XX:+ZGenerational"]);
  });

  it("has no duplicate arguments for the presets", () => {
    for (const settings of [zgc, g1]) {
      const args = jvmArgs(settings);

      expect(new Set(args).size).toBe(args.length);
    }
  });
});

describe("resolveJvmArgs", () => {
  it("labels where each argument comes from and explains it", () => {
    const resolved = resolveJvmArgs({ ...zgc, extraArgs: "-Dfile.encoding=UTF-8" });

    const sources = resolved.map((entry) => entry.source);
    expect(sources[0]).toBe("required");
    expect(sources).toContain("memory");
    expect(sources).toContain("tuning");
    expect(sources).toContain("collector");
    expect(sources[sources.length - 1]).toBe("custom");
    expect(resolved.every((entry) => entry.explanation.length > 0)).toBe(true);
  });

  it("only the DNS export is locked", () => {
    const locked = resolveJvmArgs(zgc).filter((entry) => entry.locked);

    expect(locked.map((entry) => entry.arg)).toEqual(["--add-exports=jdk.naming.dns/com.sun.jndi.dns=ALL-UNNAMED"]);
  });
});

describe("RECOMMENDED_JVM", () => {
  it("is the profile the client was measured with: ZGC and a 3 GB fixed heap", () => {
    expect(RECOMMENDED_JVM.gc).toBe("zgc");
    expect(RECOMMENDED_JVM.memoryGb).toBe(3);
    expect(RECOMMENDED_JVM.extraArgs).toBe("");
  });
});

describe("GC_LABEL", () => {
  it("names every preset", () => {
    expect(GC_LABEL.zgc).toBe("ZGC generacional");
    expect(GC_LABEL.g1).toBe("G1 ajustado");
    expect(GC_LABEL.default).toBe("Por defecto de Java");
  });
});

describe("isRecommended", () => {
  it("is true for the recommended settings, even with blank extra arguments", () => {
    expect(isRecommended(RECOMMENDED_JVM)).toBe(true);
    expect(isRecommended({ ...RECOMMENDED_JVM, extraArgs: "  \n  " })).toBe(true);
  });

  it("is false as soon as anything differs", () => {
    expect(isRecommended({ ...RECOMMENDED_JVM, memoryGb: 4 })).toBe(false);
    expect(isRecommended({ ...RECOMMENDED_JVM, gc: "g1" })).toBe(false);
    expect(isRecommended({ ...RECOMMENDED_JVM, alwaysPreTouch: false })).toBe(false);
    expect(isRecommended({ ...RECOMMENDED_JVM, extraArgs: "-Xss2M" })).toBe(false);
  });
});
