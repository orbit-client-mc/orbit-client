import { describe, expect, it } from "vitest";
import fixture from "../../fixtures/jvm-extra-args.json";
import { describeIssue, hasBlockingIssue, type IssueCode, MAX_EXTRA_ARGS_CHARS, parseExtraArgs, tokenize } from "./extra-args";
import type { GcPreset } from "./types";

interface FixtureCase {
  readonly name: string;
  readonly gc: GcPreset;
  readonly input: string;
  readonly args: readonly string[];
  readonly errors: readonly { readonly arg?: string; readonly code: string }[];
}

describe("the fixture shared with the launcher", () => {
  const cases = fixture.cases as readonly FixtureCase[];

  it("still has all its cases", () => {
    expect(cases.length).toBeGreaterThan(40);
  });

  it.each(cases.map((entry) => [entry.name, entry] as const))("%s", (_name, entry) => {
    const parsed = parseExtraArgs(entry.input, entry.gc);

    expect(parsed.args).toEqual(entry.args);
    const errors = parsed.issues
      .filter((found) => found.severity === "error")
      .map((found) => (found.arg === undefined ? { code: found.code } : { arg: found.arg, code: found.code }));
    expect(errors).toEqual(entry.errors);
  });
});

describe("tokenize", () => {
  it("splits on spaces and on new lines", () => {
    expect(tokenize("-Xss1M -Dfoo=bar\n-XX:+UseStringDeduplication").tokens).toEqual([
      "-Xss1M",
      "-Dfoo=bar",
      "-XX:+UseStringDeduplication",
    ]);
  });

  it("keeps spaces inside double quotes and drops the quotes", () => {
    expect(tokenize('-Dpath="C:\\My Folder\\x" -Xss1M').tokens).toEqual(["-Dpath=C:\\My Folder\\x", "-Xss1M"]);
  });

  it("ignores blank lines and extra whitespace", () => {
    expect(tokenize("\n  -Xss1M  \n\n   ").tokens).toEqual(["-Xss1M"]);
  });

  it("reports a quote that is never closed", () => {
    expect(tokenize('-Dpath="oops').unterminatedQuote).toBe(true);
    expect(tokenize('-Dpath="ok"').unterminatedQuote).toBe(false);
  });

  it("returns nothing for empty text", () => {
    expect(tokenize("").tokens).toEqual([]);
  });
});

describe("parseExtraArgs", () => {
  it("accepts ordinary JVM options with no issues", () => {
    const parsed = parseExtraArgs("-Xss2M -Dfile.encoding=UTF-8 -XX:+UseStringDeduplication", "zgc");

    expect(parsed.args).toHaveLength(3);
    expect(parsed.issues).toEqual([]);
  });

  it("rejects an argument that does not start with a dash", () => {
    const parsed = parseExtraArgs("Xmx4G", "zgc");

    expect(parsed.issues).toEqual([expect.objectContaining({ severity: "error", arg: "Xmx4G" })]);
  });

  it.each(["-cp", "-classpath", "--class-path", "-jar"])("blocks %s because the launcher builds the classpath", (arg) => {
    const parsed = parseExtraArgs(`${arg} something`, "zgc");

    expect(parsed.issues.some((issue) => issue.severity === "error" && issue.arg === arg)).toBe(true);
  });

  it("blocks the property that would switch on the game's own Microsoft login", () => {
    const parsed = parseExtraArgs("-Dpvpclient.msaClientId=abc", "zgc");

    expect(hasBlockingIssue(parsed)).toBe(true);
  });

  it("warns, without blocking, when an argument sets the heap that the memory control owns", () => {
    for (const arg of ["-Xmx6G", "-Xms6G", "-XX:MaxHeapSize=6g", "-XX:InitialHeapSize=1g"]) {
      const parsed = parseExtraArgs(arg, "zgc");

      expect(parsed.issues).toEqual([expect.objectContaining({ severity: "warning", arg })]);
      expect(hasBlockingIssue(parsed)).toBe(false);
    }
  });

  it("blocks a second garbage collector when a preset already chose one", () => {
    const parsed = parseExtraArgs("-XX:+UseParallelGC", "zgc");

    expect(hasBlockingIssue(parsed)).toBe(true);
  });

  it("allows a collector flag when the preset leaves the choice to Java", () => {
    expect(hasBlockingIssue(parseExtraArgs("-XX:+UseParallelGC", "default"))).toBe(false);
  });

  it("does not flag repeating the collector the preset already selects", () => {
    expect(parseExtraArgs("-XX:+UseG1GC", "g1").issues).toEqual([]);
    expect(parseExtraArgs("-XX:+UseZGC", "zgc").issues).toEqual([]);
  });

  it("blocks agents, which run outside code inside the game", () => {
    const parsed = parseExtraArgs("-javaagent:tool.jar", "zgc");

    expect(parsed.issues).toEqual([expect.objectContaining({ severity: "error", code: "agent", arg: "-javaagent:tool.jar" })]);
  });

  it("refuses text longer than the limit and returns no arguments", () => {
    const parsed = parseExtraArgs("-Xss1M ".repeat(MAX_EXTRA_ARGS_CHARS), "zgc");

    expect(parsed.args).toEqual([]);
    expect(parsed.issues).toEqual([expect.objectContaining({ severity: "error", code: "tooLong" })]);
  });

  it("words every code in Spanish and names the argument it refused", () => {
    const codes: IssueCode[] = [
      "unterminatedQuote",
      "notAnOption",
      "classpath",
      "modules",
      "agent",
      "execution",
      "gameLogin",
      "property",
      "collectorConflict",
      "controlChar",
      "nonAscii",
      "gradleProperty",
      "notAllowed",
      "tooLong",
      "heapSize",
    ];
    for (const code of codes) {
      expect(describeIssue(code, "-Xdemo").length).toBeGreaterThan(10);
    }
    expect(describeIssue("classpath", "-cp")).toContain("-cp");
  });

  it("explains that gradle's -P flags are not JVM options and shows the -D form", () => {
    const parsed = parseExtraArgs('-Pshaderpack="Mellow Shader v2.2.zip" -Pgputimers', "zgc");

    expect(parsed.args).toEqual(["-Pshaderpack=Mellow Shader v2.2.zip", "-Pgputimers"]);
    expect(parsed.issues.map((entry) => entry.code)).toEqual(["gradleProperty", "gradleProperty"]);
    expect(parsed.issues[0]?.message).toContain("-Dpvpclient.shaderpack=");
  });

  it("accepts the shader pack switches the way the dev run sets them", () => {
    const parsed = parseExtraArgs('"-Dpvpclient.shaderpack=Mellow Shader v2.2.zip" -Dpvpclient.gputimers=true', "zgc");

    expect(parsed.issues).toEqual([]);
  });

  it("blocks text with an unclosed quote", () => {
    expect(hasBlockingIssue(parseExtraArgs('-Dx="oops', "zgc"))).toBe(true);
  });

  it("never lets a line break travel inside a single argument", () => {
    const parsed = parseExtraArgs("-Dfoo=bar\n-Xss1M", "zgc");

    expect(parsed.args.every((arg) => !/[\r\n]/.test(arg))).toBe(true);
    expect(parsed.args).toEqual(["-Dfoo=bar", "-Xss1M"]);
  });
});
