package me.hazch.pvpclient.shader.shadow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.ArrayList;
import java.util.List;
import me.hazch.pvpclient.shader.program.PackConstants;
import me.hazch.pvpclient.shader.uniform.Environment;
import me.hazch.pvpclient.shader.uniform.MatrixMath;
import org.junit.jupiter.api.Test;

/** When the shadow map of the last frame can stand in for this one, and what the pack is told about it meanwhile. */
class ShadowReuseTest {

	private static final PackConstants CONSTANTS = PackConstants.parse(List.of("const float shadowDistance = 100.0;"));
	private static final float EPSILON = 1.0e-4F;
	private static final Object WORLD = new Object();

	private static Environment environmentAt(double x, double y, double z, float skyAngle) {
		Environment base = Environment.NEUTRAL;
		return new Environment(x, y, z, x, y, z, skyAngle, base.moonPhase(),
			base.eyeBlockLight(), base.eyeSkyLight(), base.eyeBlockLightSmooth(), base.eyeSkyLightSmooth(), base.eyeFluid(),
			base.rain(), base.thunder(), base.wetness(), base.nightVision(), base.blindness(), base.screenBrightness(),
			base.centerDepthSmooth(), base.temperature(), base.rainfall(), base.biome(), base.fogColor(), base.skyColor());
	}

	private static ShadowView viewAt(double x, double y, double z, float skyAngle) {
		return ShadowView.of(environmentAt(x, y, z, skyAngle), CONSTANTS);
	}

	/** Runs {@code frames} frames the way the pass does: reuse when it can, otherwise draw and say so. 'D' is a drawn frame, 'R' a reused one. */
	private static String pattern(ShadowReuse reuse, int interval, int frames) {
		StringBuilder pattern = new StringBuilder();
		ShadowView view = viewAt(0, 64, 0, 0.1F);
		for (int frame = 0; frame < frames; frame++) {
			if (reuse.canReuse(WORLD, view, interval)) {
				pattern.append('R');
			} else {
				reuse.drew(WORLD, view);
				pattern.append('D');
			}
		}
		return pattern.toString();
	}

	@Test
	void theFirstFrameHasNoMapToReuse() {
		assertThat(new ShadowReuse().canReuse(WORLD, viewAt(0, 64, 0, 0.1F), 4)).isFalse();
	}

	@Test
	void anIntervalOfOneDrawsEveryFrame() {
		assertThat(pattern(new ShadowReuse(), 1, 5)).isEqualTo("DDDDD");
	}

	@Test
	void anIntervalOfTwoDrawsEveryOtherFrame() {
		assertThat(pattern(new ShadowReuse(), 2, 7)).isEqualTo("DRDRDRD");
	}

	@Test
	void anIntervalOfThreeDrawsOnceInThree() {
		assertThat(pattern(new ShadowReuse(), 3, 7)).isEqualTo("DRRDRRD");
	}

	@Test
	void aNewWorldIsDrawnAtOnce() {
		ShadowReuse reuse = new ShadowReuse();
		ShadowView view = viewAt(0, 64, 0, 0.1F);
		reuse.drew(WORLD, view);

		assertThat(reuse.canReuse(new Object(), view, 4)).isFalse();
	}

	@Test
	void walkingOnlyALittleKeepsTheMapAndWalkingFarDrawsAgain() {
		ShadowReuse reuse = new ShadowReuse();
		reuse.drew(WORLD, viewAt(0, 64, 0, 0.1F));

		assertThat(reuse.canReuse(WORLD, viewAt(3, 64, 0, 0.1F), 4)).as("3 blocks").isTrue();
		assertThat(reuse.canReuse(WORLD, viewAt(0, 64, 9, 0.1F), 4)).as("9 blocks").isFalse();
	}

	@Test
	void aJumpOfHeightCountsAsMovingToo() {
		ShadowReuse reuse = new ShadowReuse();
		reuse.drew(WORLD, viewAt(0, 64, 0, 0.1F));

		assertThat(reuse.canReuse(WORLD, viewAt(0, 80, 0, 0.1F), 4)).isFalse();
	}

	@Test
	void theSunMovingAHairKeepsTheMapAndTimeJumpingDrawsAgain() {
		ShadowReuse reuse = new ShadowReuse();
		reuse.drew(WORLD, viewAt(0, 64, 0, 0.1F));

		assertThat(reuse.canReuse(WORLD, viewAt(0, 64, 0, 0.1005F), 4)).as("a tick or so").isTrue();
		assertThat(reuse.canReuse(WORLD, viewAt(0, 64, 0, 0.2F), 4)).as("/time set").isFalse();
	}

	@Test
	void thereIsNoMapToBeSeenBeforeTheFirstDraw() {
		assertThat(new ShadowReuse().mapSeenFrom(1.0, 2.0, 3.0)).isNull();
	}

	@Test
	void theMapIsSeenFromWhereTheEyesAreNow() {
		ShadowReuse reuse = new ShadowReuse();
		ShadowView drawn = viewAt(10.25, 64.0, -5.5, 0.1F);
		reuse.drew(WORLD, drawn);

		ShadowView seen = reuse.mapSeenFrom(10.5, 64.0, -5.0);

		assertThat(seen.eyeX()).isEqualTo(10.5);
		assertThat(seen.eyeZ()).isEqualTo(-5.0);
		assertThat(seen.shadowAngle()).isEqualTo(drawn.shadowAngle());
		assertThat(seen.projection()).containsExactly(drawn.projection());
	}

	@Test
	void whereThePlayerIsNowLooksUpTheSameTexelsAsWhereItWasWhenTheMapWasDrawn() {
		ShadowReuse reuse = new ShadowReuse();
		ShadowView drawn = viewAt(10.25, 64.0, -5.5, 0.1F);
		reuse.drew(WORLD, drawn);
		double newX = 11.0;
		double newZ = -4.25;
		ShadowView seen = reuse.mapSeenFrom(newX, 64.5, newZ);

		// A block of the world, 3 east and 2 south of the old eyes, is relative to the new eyes by the difference of the two.
		float[] wasDrawnAt = MatrixMath.transform(drawn.modelView(), 3.0F, 1.0F, 2.0F, 1.0F);
		float[] lookedUpAt = MatrixMath.transform(seen.modelView(), (float) (3.0 - (newX - 10.25)), (float) (1.0 - (64.5 - 64.0)),
			(float) (2.0 - (newZ - -5.5)), 1.0F);

		assertThat(lookedUpAt).containsExactly(wasDrawnAt, within(EPSILON));
	}
}
