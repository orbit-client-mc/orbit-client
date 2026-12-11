package me.hazch.pvpclient.shader.uniform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import me.hazch.pvpclient.shader.program.PackConstants;
import org.junit.jupiter.api.Test;

/** The values that follow their target slowly. */
class SmoothedTest {

	private static final PackConstants DEFAULTS = PackConstants.defaults();

	@Test
	void closesHalfTheDistanceInOneHalfLife() {
		// A half-life of 10 is one second.
		assertThat(Smoothed.toward(0.0F, 16.0F, 10.0F, 1.0F)).isCloseTo(8.0F, within(0.001F));
		assertThat(Smoothed.toward(0.0F, 16.0F, 10.0F, 2.0F)).isCloseTo(12.0F, within(0.001F));
	}

	@Test
	void doesNotMoveWhenNoTimePasses() {
		assertThat(Smoothed.toward(3.0F, 16.0F, 10.0F, 0.0F)).isCloseTo(3.0F, within(0.0001F));
	}

	@Test
	void aHalfLifeOfZeroJumpsToTheTarget() {
		assertThat(Smoothed.toward(3.0F, 16.0F, 0.0F, 0.016F)).isEqualTo(16.0F);
		assertThat(Smoothed.toward(3.0F, 16.0F, Float.NaN, 0.016F)).isEqualTo(16.0F);
	}

	@Test
	void startsAtTheLightWhereThePlayerIsAndDry() {
		Smoothed start = Smoothed.start(3, 15, 0.5F);

		assertThat(start.eyeBlockLight()).isEqualTo(3.0F);
		assertThat(start.eyeSkyLight()).isEqualTo(15.0F);
		assertThat(start.wetness()).isZero();
		assertThat(start.centerDepth()).isEqualTo(0.5F);
	}

	@Test
	void theEyesAdjustToADarkCaveOverAFewSeconds() {
		Smoothed smoothed = Smoothed.start(0, 15, 0.5F);
		for (int frame = 0; frame < 60; frame++) {
			smoothed = smoothed.advance(0, 0, 0.0F, 0.5F, DEFAULTS, 1.0F / 60.0F);
		}

		// The default half-life is one second: half of the light is left.
		assertThat(smoothed.eyeSkyLight()).isCloseTo(15.0F * 0.5F, within(0.05F));
	}

	@Test
	void theWorldGetsWetSlowlyAndDriesFasterThanItGetsWet() {
		PackConstants constants = PackConstants.parse(List.of("const float wetnessHalflife = 100.0;\nconst float drynessHalflife = 50.0;\n"));
		Smoothed raining = Smoothed.start(0, 15, 0.5F).advance(0, 15, 1.0F, 0.5F, constants, 10.0F);
		Smoothed drying = new Smoothed(0, 15, 1.0F, 0.5F).advance(0, 15, 0.0F, 0.5F, constants, 10.0F);

		// Ten seconds is 100 tenths of a second: one wetting half-life (half wet) and two drying half-lives (a quarter wet).
		assertThat(raining.wetness()).isCloseTo(0.5F, within(0.001F));
		assertThat(drying.wetness()).isCloseTo(0.25F, within(0.001F));
	}
}
