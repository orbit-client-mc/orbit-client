package me.hazch.pvpclient.visual.shaderpack.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class FrameClockTest {

	private static final long MILLISECOND = 1_000_000L;

	@Test
	void aFrameAddsItsLengthAndCountsOne() {
		FrameClock clock = FrameClock.START.advance(16 * MILLISECOND).advance(17 * MILLISECOND);
		assertThat(clock.timeCounter()).isCloseTo(0.033F, within(1.0E-4F));
		assertThat(clock.frameTime()).isCloseTo(0.017F, within(1.0E-4F));
		assertThat(clock.frames()).isEqualTo(2);
	}

	@Test
	void theTimeWrapsAfterAnHour() {
		FrameClock nearlyAnHour = new FrameClock(FrameClock.TIME_WRAP - 0.5F, 0.0F, 0);
		assertThat(nearlyAnHour.advance(900 * MILLISECOND).timeCounter()).isCloseTo(0.4F, within(1.0E-3F));
	}

	@Test
	void theFrameCounterWraps() {
		FrameClock last = new FrameClock(0.0F, 0.0F, FrameClock.FRAME_WRAP - 1);
		assertThat(last.advance(MILLISECOND).frames()).isZero();
	}

	@Test
	void aLongStallCountsAsOneSecond() {
		assertThat(FrameClock.START.advance(60_000_000_000L).frameTime()).isEqualTo(1.0F);
		assertThat(FrameClock.START.advance(-5L).frameTime()).isZero();
	}
}
