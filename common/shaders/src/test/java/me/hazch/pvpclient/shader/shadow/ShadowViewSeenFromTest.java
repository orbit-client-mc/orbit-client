package me.hazch.pvpclient.shader.shadow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import me.hazch.pvpclient.shader.program.PackConstants;
import me.hazch.pvpclient.shader.uniform.Environment;
import me.hazch.pvpclient.shader.uniform.FrameClock;
import me.hazch.pvpclient.shader.uniform.FrameState;
import me.hazch.pvpclient.shader.uniform.MatrixMath;
import me.hazch.pvpclient.shader.uniform.UniformValue;
import me.hazch.pvpclient.shader.uniform.Uniforms;
import org.junit.jupiter.api.Test;

/** A shadow map that is kept for a few frames is still read through the matrices it was drawn with. */
class ShadowViewSeenFromTest {

	private static final float EPSILON = 1.0e-3F;

	private static Environment environmentAt(double x, double y, double z) {
		Environment base = Environment.NEUTRAL;
		return new Environment(x, y, z, x, y, z, 0.1F, base.moonPhase(),
			base.eyeBlockLight(), base.eyeSkyLight(), base.eyeBlockLightSmooth(), base.eyeSkyLightSmooth(), base.eyeFluid(),
			base.rain(), base.thunder(), base.wetness(), base.nightVision(), base.blindness(), base.screenBrightness(),
			base.centerDepthSmooth(), base.temperature(), base.rainfall(), base.biome(), base.fogColor(), base.skyColor());
	}

	private static PackConstants constants(String text) {
		return PackConstants.parse(List.of(text));
	}

	@Test
	void fromTheEyesItWasDrawnFromItIsTheSameView() {
		ShadowView view = ShadowView.of(environmentAt(5.5, 70.0, -3.25), constants(""));

		ShadowView seen = view.seenFrom(5.5, 70.0, -3.25);

		assertThat(seen.modelView()).containsExactly(view.modelView(), within(EPSILON));
	}

	@Test
	void theSamePointOfTheWorldLandsOnTheSameTexelFromAnyOtherEyes() {
		ShadowView view = ShadowView.of(environmentAt(100.3, 64.0, -50.7), constants("const float shadowIntervalSize = 2.0;"));
		double newX = 100.9;
		double newY = 64.4;
		double newZ = -51.2;
		ShadowView seen = view.seenFrom(newX, newY, newZ);

		// The world point (103, 66, -48), relative to each pair of eyes.
		float[] drawn = MatrixMath.transform(view.modelView(), (float) (103.0 - 100.3), (float) (66.0 - 64.0), (float) (-48.0 + 50.7), 1.0F);
		float[] read = MatrixMath.transform(seen.modelView(), (float) (103.0 - newX), (float) (66.0 - newY), (float) (-48.0 - newZ), 1.0F);

		assertThat(read).containsExactly(drawn, within(EPSILON));
	}

	@Test
	void theProjectionAndTheAngleAreTheOnesTheMapWasDrawnWith() {
		ShadowView view = ShadowView.of(environmentAt(0, 64, 0), constants("const float shadowDistance = 90.0;"));

		ShadowView seen = view.seenFrom(4.0, 64.0, 4.0);

		assertThat(seen.projection()).containsExactly(view.projection());
		assertThat(seen.shadowAngle()).isEqualTo(view.shadowAngle());
	}

	@Test
	void theViewCarriesWhereItsEyesAre() {
		ShadowView view = ShadowView.of(environmentAt(1.5, 2.5, 3.5), constants(""));

		assertThat(view.eyeX()).isEqualTo(1.5);
		assertThat(view.eyeY()).isEqualTo(2.5);
		assertThat(view.eyeZ()).isEqualTo(3.5);
	}

	@Test
	void theUniformsSayWhatTheMapWasDrawnWith() {
		PackConstants constants = constants("");
		ShadowView drawn = ShadowView.of(environmentAt(10.0, 64.0, 10.0), constants);
		// The map snaps to a grid, and its camera only steps from one cell to the next: past the edge of the cell the map was drawn in,
		// this frame's own shadow camera is not the one the map has.
		Environment now = environmentAt(12.75, 64.0, 10.0);
		ShadowView seen = drawn.seenFrom(now.cameraX(), now.cameraY(), now.cameraZ());
		FrameState frame = new FrameState(16, 16, MatrixMath.identity(), MatrixMath.identity(), MatrixMath.identity(),
			MatrixMath.identity(), FrameClock.START, 0L, now, constants, java.util.Map.of(), seen);

		var uniforms = Uniforms.compute(frame);

		assertThat(((UniformValue.OfMat4) uniforms.get("shadowModelView")).values()).containsExactly(seen.modelView());
		assertThat(((UniformValue.OfMat4) uniforms.get("shadowModelView")).values())
			.isNotEqualTo(ShadowView.of(now, constants).modelView());
	}

	@Test
	void withoutAMapTheUniformsComeFromTheCameraAsBefore() {
		PackConstants constants = constants("");
		Environment now = environmentAt(10.75, 64.0, 10.0);
		FrameState frame = new FrameState(16, 16, MatrixMath.identity(), MatrixMath.identity(), MatrixMath.identity(),
			MatrixMath.identity(), FrameClock.START, 0L, now, constants);

		var uniforms = Uniforms.compute(frame);

		assertThat(((UniformValue.OfMat4) uniforms.get("shadowModelView")).values())
			.containsExactly(ShadowView.of(now, constants).modelView());
	}
}
