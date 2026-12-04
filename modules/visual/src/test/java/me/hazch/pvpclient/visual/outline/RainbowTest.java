package me.hazch.pvpclient.visual.outline;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RainbowTest {

	private static final long PERIOD = 4_000_000_000L;

	@Test
	void startsAtPureRed() {
		assertThat(Rainbow.rgb(0, PERIOD)).isEqualTo(0xFF0000);
	}

	@Test
	void repeatsEveryPeriod() {
		assertThat(Rainbow.rgb(1_000_000_000L, PERIOD)).isEqualTo(Rainbow.rgb(1_000_000_000L + PERIOD, PERIOD));
	}

	@Test
	void aThirdOfTheWayIsGreen() {
		assertThat(Rainbow.rgb(PERIOD / 3, PERIOD)).isEqualTo(0x00FF00);
	}

	@Test
	void neverReturnsAlphaBits() {
		assertThat(Rainbow.rgb(2_345_678_901L, PERIOD)).isLessThanOrEqualTo(0xFFFFFF);
	}
}
