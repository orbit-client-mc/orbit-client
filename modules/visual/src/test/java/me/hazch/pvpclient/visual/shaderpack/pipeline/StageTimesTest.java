package me.hazch.pvpclient.visual.shaderpack.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class StageTimesTest {

	private static final long MS = 1_000_000L;

	@Test
	void aStageLastsUntilTheNextMarkAndTheLastOneUntilTheEndOfTheFrame() {
		StageTimes times = new StageTimes();
		times.addFrame(List.of("world", "composite0"), new long[] {0, 8 * MS}, 12 * MS);

		assertThat(times.averages()).extracting(StageTimes.Entry::label).containsExactly("world", "composite0");
		assertThat(times.averages().get(0).millis()).isCloseTo(8.0, within(1.0E-9));
		assertThat(times.averages().get(1).millis()).isCloseTo(4.0, within(1.0E-9));
		assertThat(times.frameMillis()).isCloseTo(12.0, within(1.0E-9));
	}

	@Test
	void aLabelMarkedTwiceInAFrameAddsUp() {
		StageTimes times = new StageTimes();
		// The world is left for the sky and comes back, as in a real frame.
		times.addFrame(List.of("world", "sky", "world"), new long[] {0, 2 * MS, 3 * MS}, 10 * MS);

		assertThat(times.averages()).hasSize(2);
		assertThat(times.averages().get(0).label()).isEqualTo("world");
		assertThat(times.averages().get(0).millis()).isCloseTo(9.0, within(1.0E-9));
		assertThat(times.averages().get(1).millis()).isCloseTo(1.0, within(1.0E-9));
	}

	@Test
	void theAverageIsPerFrame() {
		StageTimes times = new StageTimes();
		times.addFrame(List.of("a"), new long[] {0}, 10 * MS);
		times.addFrame(List.of("a"), new long[] {0}, 20 * MS);

		assertThat(times.frames()).isEqualTo(2);
		assertThat(times.averages().get(0).millis()).isCloseTo(15.0, within(1.0E-9));
		assertThat(times.frameMillis()).isCloseTo(15.0, within(1.0E-9));
	}

	@Test
	void stagesAreRankedLongestFirstWithTheirShareOfTheFrame() {
		StageTimes times = new StageTimes();
		times.addFrame(List.of("small", "big"), new long[] {0, 1 * MS}, 5 * MS);

		assertThat(times.averages()).extracting(StageTimes.Entry::label).containsExactly("big", "small");
		assertThat(times.averages().get(0).share()).isCloseTo(0.8, within(1.0E-9));
		assertThat(times.averages().get(1).share()).isCloseTo(0.2, within(1.0E-9));
	}

	@Test
	void aTimestampThatGoesBackwardsCountsAsNothing() {
		StageTimes times = new StageTimes();
		times.addFrame(List.of("a", "b"), new long[] {5 * MS, 2 * MS}, 4 * MS);

		assertThat(times.averages()).extracting(StageTimes.Entry::label).containsExactly("b", "a");
		assertThat(times.averages().get(0).millis()).isCloseTo(2.0, within(1.0E-9));
		assertThat(times.averages().get(1).millis()).isZero();
	}

	@Test
	void labelsBeyondTheLimitShareOneEntry() {
		StageTimes times = new StageTimes();
		List<String> labels = new ArrayList<>();
		long[] stamps = new long[StageTimes.MAX_LABELS + 3];
		for (int i = 0; i < stamps.length; i++) {
			labels.add("stage" + i);
			stamps[i] = i * MS;
		}
		times.addFrame(labels, stamps, stamps.length * MS);

		assertThat(times.averages()).hasSize(StageTimes.MAX_LABELS + 1);
		StageTimes.Entry other = times.averages().stream().filter(e -> e.label().equals(StageTimes.OTHER)).findFirst().orElseThrow();
		assertThat(other.millis()).isCloseTo(3.0, within(1.0E-9));
	}

	@Test
	void marksAndTimestampsMustMatch() {
		StageTimes times = new StageTimes();
		assertThatThrownBy(() -> times.addFrame(List.of("a", "b"), new long[] {0}, MS)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void aFrameWithoutMarksIsNotCounted() {
		StageTimes times = new StageTimes();
		times.addFrame(List.of(), new long[0], MS);

		assertThat(times.frames()).isZero();
		assertThat(times.averages()).isEmpty();
	}

	@Test
	void resetStartsANewWindow() {
		StageTimes times = new StageTimes();
		times.addFrame(List.of("a"), new long[] {0}, 10 * MS);
		times.reset();

		assertThat(times.frames()).isZero();
		assertThat(times.frameMillis()).isZero();
		assertThat(times.averages()).isEmpty();
	}

	@Test
	void theDescriptionGivesTheFrameAndTheTopStagesWithTheirShare() {
		StageTimes times = new StageTimes();
		times.addFrame(List.of("world", "composite0", "final"), new long[] {0, 5 * MS, 9 * MS}, 10 * MS);

		List<String> lines = times.describe(2);

		assertThat(lines).hasSize(3);
		assertThat(lines.get(0)).contains("10.00 ms").contains("100 FPS").contains("1 frame");
		assertThat(lines.get(1)).contains("5.00 ms").contains("50%").contains("world");
		assertThat(lines.get(2)).contains("4.00 ms").contains("40%").contains("composite0");
	}

	@Test
	void cpuTimeIsKeptPerStageNextToTheGpuTime() {
		StageTimes times = new StageTimes();
		times.addFrame(List.of("world", "composite0"), new long[] {0, 8 * MS}, 12 * MS,
			new long[] {100 * MS, 101 * MS}, 110 * MS);

		assertThat(entry(times, "world").millis()).isCloseTo(8.0, within(1.0E-9));
		assertThat(entry(times, "world").cpuMillis()).isCloseTo(1.0, within(1.0E-9));
		assertThat(entry(times, "composite0").millis()).isCloseTo(4.0, within(1.0E-9));
		assertThat(entry(times, "composite0").cpuMillis()).isCloseTo(9.0, within(1.0E-9));
	}

	@Test
	void stagesAreRankedByTheLongerOfTheirGpuAndCpuTime() {
		StageTimes times = new StageTimes();
		times.addFrame(List.of("gpuHeavy", "cpuHeavy"), new long[] {0, 6 * MS}, 7 * MS, new long[] {0, 1 * MS}, 9 * MS);

		assertThat(times.averages()).extracting(StageTimes.Entry::label).containsExactly("cpuHeavy", "gpuHeavy");
	}

	@Test
	void cpuTimeAlsoSharesTheOtherEntryPastTheLimit() {
		StageTimes times = new StageTimes();
		List<String> labels = new ArrayList<>();
		long[] stamps = new long[StageTimes.MAX_LABELS + 2];
		for (int i = 0; i < stamps.length; i++) {
			labels.add("stage" + i);
			stamps[i] = i * MS;
		}
		times.addFrame(labels, stamps, stamps.length * MS, stamps, stamps.length * MS);

		assertThat(entry(times, StageTimes.OTHER).cpuMillis()).isCloseTo(2.0, within(1.0E-9));
	}

	@Test
	void theDescriptionShowsCpuOnlyWhenThereIsCpuData() {
		StageTimes withCpu = new StageTimes();
		withCpu.addFrame(List.of("world"), new long[] {0}, 10 * MS, new long[] {0}, 10 * MS);
		StageTimes withoutCpu = new StageTimes();
		withoutCpu.addFrame(List.of("world"), new long[] {0}, 10 * MS);

		assertThat(withCpu.describe(1).get(1)).contains("GPU").contains("CPU");
		assertThat(withoutCpu.describe(1).get(1)).doesNotContain("CPU");
	}

	@Test
	void cpuStampsMustMatchTheLabelsToo() {
		StageTimes times = new StageTimes();
		assertThatThrownBy(() -> times.addFrame(List.of("a", "b"), new long[] {0, MS}, 2 * MS, new long[] {0}, MS))
			.isInstanceOf(IllegalArgumentException.class);
	}

	private static StageTimes.Entry entry(StageTimes times, String label) {
		return times.averages().stream().filter(e -> e.label().equals(label)).findFirst().orElseThrow();
	}

	@Test
	void nothingMeasuredSaysSo() {
		assertThat(new StageTimes().describe(5)).hasSize(1);
		assertThat(new StageTimes().describe(5).get(0)).contains("no frames");
	}
}
