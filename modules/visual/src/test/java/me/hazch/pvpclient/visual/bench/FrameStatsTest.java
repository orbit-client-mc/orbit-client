package me.hazch.pvpclient.visual.bench;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.within;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class FrameStatsTest {

	private static final double EPSILON = 1.0e-9;
	private static final long MS = 1_000_000L;

	/** Frames of 1 ms, 2 ms ... {@code count} ms, in a shuffled order. */
	private static long[] oneToN(int count) {
		long[] nanos = new long[count];
		for (int i = 0; i < count; i++) {
			nanos[i] = ((long) ((i * 37) % count) + 1) * MS;
		}
		return nanos;
	}

	@Test
	void theMeanMinAndMaxAreThoseOfTheFrames() {
		FrameStats stats = FrameStats.of(new long[] {10 * MS, 20 * MS, 30 * MS}, 3);

		assertThat(stats.frames()).isEqualTo(3);
		assertThat(stats.meanMs()).isCloseTo(20.0, within(EPSILON));
		assertThat(stats.minMs()).isCloseTo(10.0, within(EPSILON));
		assertThat(stats.maxMs()).isCloseTo(30.0, within(EPSILON));
		assertThat(stats.seconds()).isCloseTo(0.06, within(EPSILON));
		assertThat(stats.meanFps()).isCloseTo(50.0, within(EPSILON));
	}

	@Test
	void aPercentileIsTheTimeThatShareOfTheFramesDidNotExceed() {
		FrameStats stats = FrameStats.of(oneToN(100), 100);

		assertThat(stats.p50Ms()).isCloseTo(50.0, within(EPSILON));
		assertThat(stats.p95Ms()).isCloseTo(95.0, within(EPSILON));
		assertThat(stats.p99Ms()).isCloseTo(99.0, within(EPSILON));
	}

	@Test
	void theOnePercentLowIsTheRateOfTheSlowestFramesTogether() {
		long[] nanos = new long[200];
		Arrays.fill(nanos, 10 * MS);
		nanos[17] = 100 * MS;
		nanos[150] = 50 * MS;

		FrameStats stats = FrameStats.of(nanos, 200);

		// 1% of 200 frames is the two slowest: (100 + 50) / 2 = 75 ms, 13.33 fps.
		assertThat(stats.lowFps()).isCloseTo(1000.0 / 75.0, within(1.0e-6));
	}

	@Test
	void withFewFramesTheLowIsTheSlowestOne() {
		FrameStats stats = FrameStats.of(new long[] {5 * MS, 40 * MS, 5 * MS}, 3);

		assertThat(stats.lowFps()).isCloseTo(25.0, within(EPSILON));
	}

	@Test
	void theQuartersAreTheMeansOfEachFourthInOrder() {
		long[] nanos = new long[8];
		Arrays.fill(nanos, 0, 2, 20 * MS);
		Arrays.fill(nanos, 2, 4, 10 * MS);
		Arrays.fill(nanos, 4, 6, 10 * MS);
		Arrays.fill(nanos, 6, 8, 30 * MS);

		assertThat(FrameStats.of(nanos, 8).quarterMeansMs()).containsExactly(20.0, 10.0, 10.0, 30.0);
	}

	@Test
	void onlyTheFirstCountEntriesAreUsed() {
		long[] nanos = {10 * MS, 10 * MS, 999 * MS, 999 * MS};

		assertThat(FrameStats.of(nanos, 2).maxMs()).isCloseTo(10.0, within(EPSILON));
	}

	@Test
	void noFramesIsAMistake() {
		assertThatIllegalArgumentException().isThrownBy(() -> FrameStats.of(new long[4], 0));
		assertThatIllegalArgumentException().isThrownBy(() -> FrameStats.of(new long[4], 5));
	}
}
