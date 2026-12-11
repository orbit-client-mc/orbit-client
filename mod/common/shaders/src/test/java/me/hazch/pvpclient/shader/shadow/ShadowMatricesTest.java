package me.hazch.pvpclient.shader.shadow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import me.hazch.pvpclient.shader.uniform.Celestial;
import me.hazch.pvpclient.shader.uniform.MatrixMath;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;

/** The matrices of the shadow camera: an orthographic view from the light, centred on the player. */
class ShadowMatricesTest {

	private static final Offset<Float> EPS = within(0.0005F);

	@Test
	void theProjectionIsOrthographicOverTheShadowDistanceOnEachSide() {
		float[] projection = ShadowMatrices.projection(110.0F);

		// Same values OptiFine's own orthographic projection has for shadowDistance 110 (near 0.05, far 256).
		assertThat(projection[0]).isCloseTo(1.0F / 110.0F, EPS);
		assertThat(projection[5]).isCloseTo(1.0F / 110.0F, EPS);
		assertThat(projection[10]).isCloseTo(-0.007814F, within(0.00001F));
		assertThat(projection[14]).isCloseTo(-1.000391F, within(0.00001F));
		assertThat(projection[15]).isCloseTo(1.0F, EPS);
		assertThat(projection[11]).isCloseTo(0.0F, EPS);
	}

	@Test
	void aPointOnTheLightsAxisInFrontOfThePlayerIsInsideTheShadowMap() {
		float[] modelView = ShadowMatrices.modelView(0.25F, 0.0F, 0.0F, 0, 0, 0);
		float[] projection = ShadowMatrices.projection(100.0F);
		float[] clip = MatrixMath.transform(MatrixMath.multiply(projection, modelView), 0.0F, 0.0F, 0.0F, 1.0F);

		assertThat(clip[0] / clip[3]).isCloseTo(0.0F, EPS);
		assertThat(clip[1] / clip[3]).isCloseTo(0.0F, EPS);
		assertThat(clip[2] / clip[3]).isBetween(-1.0F, 1.0F);
	}

	@Test
	void theViewLooksFromTheLightTowardThePlayer() {
		// At noon with no tilt the light is overhead: the shadow camera looks straight down, so a point lower than the
		// player is farther from it (more negative z in view space) than the player is.
		float[] modelView = ShadowMatrices.modelView(0.25F, 0.0F, 0.0F, 0, 0, 0);

		float[] above = MatrixMath.transform(modelView, 0.0F, 10.0F, 0.0F, 1.0F);
		float[] below = MatrixMath.transform(modelView, 0.0F, -10.0F, 0.0F, 1.0F);

		assertThat(above[2]).isGreaterThan(below[2]);
		assertThat(above[0]).isCloseTo(0.0F, EPS);
		assertThat(above[1]).isCloseTo(0.0F, EPS);
	}

	@Test
	void shadowsAreSnappedToAGridSoTheMapDoesNotShimmerAsThePlayerWalks() {
		float[] here = ShadowMatrices.modelView(0.25F, 0.0F, 2.0F, 0.0, 0.0, 0.0);
		float[] stepped = ShadowMatrices.modelView(0.25F, 0.0F, 2.0F, 2.0, 0.0, 2.0);
		float[] inBetween = ShadowMatrices.modelView(0.25F, 0.0F, 2.0F, 1.0, 0.0, 1.0);

		// Moving a whole grid cell gives the same matrix; moving half a cell does not.
		assertThat(stepped).containsExactly(here, EPS);
		assertThat(inBetween).isNotEqualTo(here);
	}

	@Test
	void withNoIntervalThereIsNoSnapping() {
		float[] a = ShadowMatrices.modelView(0.25F, 0.0F, 0.0F, 1.5, 2.5, 3.5);
		float[] b = ShadowMatrices.modelView(0.25F, 0.0F, 0.0F, 0.0, 0.0, 0.0);

		assertThat(a).containsExactly(b, EPS);
	}

	@Test
	void theMatricesAreFiniteAndInvertibleForEveryTimeOfDay() {
		for (float angle = 0.0F; angle < 1.0F; angle += 0.0625F) {
			float[] modelView = ShadowMatrices.modelView(Celestial.of(angle, -40.0F, MatrixMath.identity()).shadowAngle(), -40.0F, 2.0F,
				123.4, 64.0, -500.5);
			for (float value : modelView) {
				assertThat(value).isFinite();
			}
			float[] product = MatrixMath.multiply(modelView, MatrixMath.invert(modelView));
			assertThat(product).containsExactly(MatrixMath.identity(), EPS);
		}
	}
}
