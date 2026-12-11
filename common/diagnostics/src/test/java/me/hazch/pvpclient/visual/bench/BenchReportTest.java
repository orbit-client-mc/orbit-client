package me.hazch.pvpclient.visual.bench;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BenchReportTest {

	private static final long MS = 1_000_000L;

	private Locale saved;

	@BeforeEach
	void useASpanishComputer() {
		saved = Locale.getDefault();
		Locale.setDefault(Locale.forLanguageTag("es-ES"));
	}

	@AfterEach
	void restoreTheLocale() {
		Locale.setDefault(saved);
	}

	private static BenchReport.Meta meta(boolean vsync, boolean priming, boolean truncated, boolean gpuTimers) {
		return new BenchReport.Meta("reuse-on", "2026-11-25T12:00:00Z", "BSL", true, List.of("visual.shadowReuse=false"), true, 2, false,
			vsync, 22, 1920, 1009, gpuTimers, priming, truncated, 20_261_125L, 48, 45, 6000, "NVIDIA GeForce GTX 1650 SUPER");
	}

	private static FrameStats steady() {
		long[] nanos = new long[400];
		Arrays.fill(nanos, Math.round(10.9 * MS));
		return FrameStats.of(nanos, nanos.length);
	}

	@Test
	void aCleanRunHasNoWarnings() {
		assertThat(BenchReport.warnings(meta(false, false, false, false), steady())).isEmpty();
	}

	@Test
	void eachThingThatMakesARunNotComparableIsWarnedOf() {
		List<String> warnings = BenchReport.warnings(meta(true, true, true, true), steady());

		assertThat(warnings).hasSize(4);
		assertThat(warnings).anyMatch(w -> w.contains("generated the world"));
		assertThat(warnings).anyMatch(w -> w.contains("too slow"));
		assertThat(warnings).anyMatch(w -> w.contains("vsync"));
		assertThat(warnings).anyMatch(w -> w.contains("GPU timers"));
	}

	@Test
	void aFirstQuarterSlowerThanTheRestIsWarnedOf() {
		long[] nanos = new long[400];
		Arrays.fill(nanos, 0, 100, 16 * MS);
		Arrays.fill(nanos, 100, 400, 10 * MS);

		List<String> warnings = BenchReport.warnings(meta(false, false, false, false), FrameStats.of(nanos, 400));

		assertThat(warnings).singleElement().satisfies(w -> assertThat(w).contains("first quarter"));
	}

	@Test
	void aSlowEndIsNotTakenForSettling() {
		long[] nanos = new long[400];
		Arrays.fill(nanos, 0, 300, 10 * MS);
		Arrays.fill(nanos, 300, 400, 16 * MS);

		assertThat(BenchReport.warnings(meta(false, false, false, false), FrameStats.of(nanos, 400))).isEmpty();
	}

	@Test
	void theLogSaysWhatWasMeasuredWithADotInTheNumbers() {
		List<String> lines = BenchReport.summary(meta(false, false, false, false), steady());

		assertThat(lines).allSatisfy(line -> assertThat(line).startsWith("BENCH "));
		String text = String.join("\n", lines);
		assertThat(text).contains("label=reuse-on pack=BSL frames=400");
		assertThat(text).contains("mean 10.900 ms (91.7 fps)");
		assertThat(text).contains("shadowReuse=true/2 effectsWithPack=false vsync=false renderDistance=22");
		assertThat(text).contains("overrides=[visual.shadowReuse=false]");
		assertThat(text).doesNotContain("10,9");
	}

	@Test
	void theLogHasTheWarningsToo() {
		List<String> lines = BenchReport.summary(meta(true, false, false, false), steady());

		assertThat(lines).anyMatch(line -> line.startsWith("BENCH WARNING ") && line.contains("vsync"));
	}

	@Test
	void noPackIsSaidAsNone() {
		BenchReport.Meta without = new BenchReport.Meta("", "now", null, false, List.of(), false, 2, false, false, 12, 854, 480, false,
			false, false, 1L, 0, 45, 6000, null);

		assertThat(BenchReport.summary(without, steady()).get(0)).contains("pack=none");
		assertThat(BenchReport.json(without, steady())).contains("\"pack\": null").contains("\"gpu\": null");
	}

	@Test
	void theFileHoldsWhatTheRunWasDoneWithAndTheNumbersWithADot() {
		String json = BenchReport.json(meta(false, false, false, false), steady());

		assertThat(json).startsWith("{\n").endsWith("}\n");
		assertThat(json).contains("\"label\": \"reuse-on\"").contains("\"pack\": \"BSL\"").contains("\"packRunning\": true");
		assertThat(json).contains("\"overrides\": [\"visual.shadowReuse=false\"]").contains("\"shadowReuseFrames\": 2");
		assertThat(json).contains("\"renderDistance\": 22").contains("\"seed\": 20261125").contains("\"primingRun\": false");
		assertThat(json).contains("\"frames\": 400").contains("\"meanMs\": 10.900").contains("\"p99Ms\": 10.900");
		assertThat(json).contains("\"quarterMeansMs\": [10.900, 10.900, 10.900, 10.900]");
		assertThat(json).contains("\"warnings\": []");
		assertThat(json).doesNotContain("10,9");
	}

	@Test
	void everyLineButTheLastOfTheFileEndsInACommaAndTheLastDoesNot() {
		String[] lines = BenchReport.json(meta(true, true, false, false), steady()).split("\n");

		for (int i = 1; i < lines.length - 2; i++) {
			assertThat(lines[i]).as("line %d", i).endsWith(",");
		}
		assertThat(lines[lines.length - 2]).startsWith("  \"warnings\":").doesNotEndWith(",");
		assertThat(lines[lines.length - 1]).isEqualTo("}");
	}

	@Test
	void textIsQuotedSoItCannotBreakTheFile() {
		assertThat(BenchReport.quote("a\"b\\c\nd\te\u0001")).isEqualTo("\"a\\\"b\\\\c\\nd\\te\\u0001\"");
	}
}
