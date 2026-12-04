package me.hazch.pvpclient.visual.shaderpack.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;

/** Where the sun, the moon and "up" are, in the view space a pack's programs work in. */
class CelestialTest {

	private static final Offset<Float> EPS = within(0.001F);

	private static float[] view() {
		return MatrixMath.identity();
	}

	@Test
	void atNoonTheSunIsStraightUpAndTheMoonStraightDown() {
		Celestial noon = Celestial.of(0.0F, 0.0F, view());

		assertThat(noon.sunPosition()).containsExactly(new float[] {0.0F, 100.0F, 0.0F}, EPS);
		assertThat(noon.moonPosition()).containsExactly(new float[] {0.0F, -100.0F, 0.0F}, EPS);
		assertThat(noon.upPosition()).containsExactly(new float[] {0.0F, 100.0F, 0.0F}, EPS);
		assertThat(noon.isDay()).isTrue();
		assertThat(noon.shadowLightPosition()).containsExactly(noon.sunPosition(), EPS);
	}

	@Test
	void atMidnightTheMoonIsUpAndItCastsTheShadows() {
		Celestial midnight = Celestial.of(0.5F, 0.0F, view());

		assertThat(midnight.sunPosition()).containsExactly(new float[] {0.0F, -100.0F, 0.0F}, EPS);
		assertThat(midnight.moonPosition()).containsExactly(new float[] {0.0F, 100.0F, 0.0F}, EPS);
		assertThat(midnight.isDay()).isFalse();
		assertThat(midnight.shadowLightPosition()).containsExactly(midnight.moonPosition(), EPS);
	}

	@Test
	void theSunSetsInTheWest() {
		// A quarter of a day after noon the sun is on the horizon; the sun path is mirrored so that it goes down at -X.
		Celestial sunset = Celestial.of(0.25F, 0.0F, view());

		assertThat(sunset.sunPosition()[0]).isCloseTo(-100.0F, EPS);
		assertThat(sunset.sunPosition()[1]).isCloseTo(0.0F, EPS);
	}

	@Test
	void sunAngleIsZeroAtSunriseAndAQuarterAtNoon() {
		assertThat(Celestial.sunAngle(0.0F)).isCloseTo(0.25F, EPS);
		assertThat(Celestial.sunAngle(0.25F)).isCloseTo(0.5F, EPS);
		assertThat(Celestial.sunAngle(0.5F)).isCloseTo(0.75F, EPS);
		assertThat(Celestial.sunAngle(0.75F)).isCloseTo(0.0F, EPS);
		assertThat(Celestial.sunAngle(0.9F)).isCloseTo(0.15F, EPS);
	}

	@Test
	void shadowAngleRestartsAtNight() {
		assertThat(Celestial.of(0.0F, 0.0F, view()).shadowAngle()).isCloseTo(0.25F, EPS);
		assertThat(Celestial.of(0.5F, 0.0F, view()).shadowAngle()).isCloseTo(0.25F, EPS);
	}

	@Test
	void theSunPathRotationTiltsTheSunAwayFromTheEastWestLine() {
		Celestial tilted = Celestial.of(0.0F, 90.0F, view());

		// At noon with the path tilted a quarter turn the sun is where the tilt axis sends "up".
		assertThat(tilted.sunPosition()[1]).isCloseTo(0.0F, EPS);
		assertThat(Math.abs(tilted.sunPosition()[0]) + Math.abs(tilted.sunPosition()[2])).isCloseTo(100.0F, EPS);
	}

	@Test
	void positionsFollowTheCameraBecauseTheyAreInViewSpace() {
		// A view matrix that is a quarter turn about X sends the world's "up" to +Z of the view space.
		float[] lookingUp = MatrixMath.rotationX(90.0F);
		Celestial noon = Celestial.of(0.0F, 0.0F, lookingUp);

		assertThat(noon.upPosition()[0]).isCloseTo(0.0F, EPS);
		assertThat(noon.upPosition()[1]).isCloseTo(0.0F, EPS);
		assertThat(noon.upPosition()[2]).isCloseTo(100.0F, EPS);
	}
}
