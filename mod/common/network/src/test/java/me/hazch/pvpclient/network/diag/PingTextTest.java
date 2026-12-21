package me.hazch.pvpclient.network.diag;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PingTextTest {

	@Test
	void showsTheMeasuredRoundTripRounded() {
		assertThat(PingText.of(41.6, "70")).isEqualTo("Ping 42 ms");
	}

	@Test
	void fallsBackToThePlayerListWhileThereIsNoMeasurement() {
		assertThat(PingText.of(Double.NaN, "70")).isEqualTo("Ping 70 ms");
	}

	@Test
	void showsADashWhenNothingIsKnown() {
		assertThat(PingText.of(Double.NaN, "-")).isEqualTo("Ping -");
	}

	@Test
	void colourFollowsTheLatencyAndKeepsTheTextColourWhileUnknown() {
		org.assertj.core.api.Assertions.assertThat(PingText.color(PingText.millis(79.4, "-"), 1)).isEqualTo(PingText.GOOD);
		org.assertj.core.api.Assertions.assertThat(PingText.color(PingText.millis(Double.NaN, "80"), 1)).isEqualTo(PingText.FAIR);
		org.assertj.core.api.Assertions.assertThat(PingText.color(150, 1)).isEqualTo(PingText.BAD);
		org.assertj.core.api.Assertions.assertThat(PingText.color(PingText.millis(Double.NaN, "-"), 1)).isEqualTo(1);
	}
}
