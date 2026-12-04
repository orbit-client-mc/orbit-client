package me.hazch.pvpclient.visual.bench;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class FrameTimesTest {

	private static final long MS = 1_000_000L;

	@Test
	void theFirstCallOnlyStartsTheClock() {
		FrameTimes times = new FrameTimes();

		times.frame(5_000 * MS);

		assertThat(times.count()).isZero();
		assertThat(times.stats()).isNull();
	}

	@Test
	void aFrameIsTheTimeSinceTheOneBefore() {
		FrameTimes times = new FrameTimes();
		times.frame(100 * MS);
		times.frame(110 * MS);
		times.frame(130 * MS);

		assertThat(times.count()).isEqualTo(2);
		assertThat(times.stats().meanMs()).isCloseTo(15.0, within(1.0e-9));
		assertThat(times.stats().maxMs()).isCloseTo(20.0, within(1.0e-9));
	}

	@Test
	void growsPastItsFirstSizeWithoutLosingFrames() {
		FrameTimes times = new FrameTimes();
		long now = 0;
		for (int i = 0; i < 20_000; i++) {
			times.frame(now);
			now += MS;
		}

		assertThat(times.count()).isEqualTo(19_999);
		assertThat(times.stats().meanMs()).isCloseTo(1.0, within(1.0e-9));
	}
}
