package me.hazch.pvpclient.network.interpolation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class InterpolationStepsTest {

	@Test
	void keepsVanillaUntilJitterIsMeasured() {
		assertThat(InterpolationSteps.forJitter(Double.NaN)).isEqualTo(InterpolationSteps.VANILLA);
	}

	@Test
	void followsTheServerClosestOnASteadyConnection() {
		assertThat(InterpolationSteps.forJitter(0.0)).isEqualTo(1);
		assertThat(InterpolationSteps.forJitter(3.9)).isEqualTo(1);
	}

	@Test
	void usesTwoTicksWithModerateJitter() {
		assertThat(InterpolationSteps.forJitter(4.0)).isEqualTo(2);
		assertThat(InterpolationSteps.forJitter(9.6)).isEqualTo(2);
	}

	@Test
	void fallsBackToVanillaOnAJitteryConnection() {
		assertThat(InterpolationSteps.forJitter(12.0)).isEqualTo(3);
		assertThat(InterpolationSteps.forJitter(40.0)).isEqualTo(3);
	}

	@Test
	void neverInterpolatesFasterThanTheServerUpdatesThePlayer() {
		assertThat(InterpolationSteps.of(1.5, 2)).isEqualTo(2);
		assertThat(InterpolationSteps.of(1.5, 1)).isEqualTo(1);
	}

	@Test
	void staysWithinVanillaLength() {
		assertThat(InterpolationSteps.of(40.0, 3)).isEqualTo(3);
		assertThat(InterpolationSteps.of(Double.NaN, 1)).isEqualTo(3);
	}
}
