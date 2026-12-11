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

/** The camera of the shadow map: one source for the uniforms and for the pass that draws it. */
class ShadowViewTest {

	private static final float EPSILON = 1.0e-3F;

	private static PackConstants constants(String text) {
		return PackConstants.parse(List.of(text));
	}

	private static ShadowView viewOf(PackConstants constants) {
		return ShadowView.of(Environment.NEUTRAL, constants);
	}

	@Test
	void theMatricesAreTheOnesTheUniformsCarry() {
		PackConstants constants = constants("const float shadowDistance = 90.0;\nconst float sunPathRotation = 30.0;");
		Environment environment = Environment.NEUTRAL;
		FrameState frame = new FrameState(16, 16, MatrixMath.identity(), MatrixMath.identity(), MatrixMath.identity(),
			MatrixMath.identity(), FrameClock.START, 0L, environment, constants);

		ShadowView view = ShadowView.of(environment, constants);
		var uniforms = Uniforms.compute(frame);

		assertThat(((UniformValue.OfMat4) uniforms.get("shadowModelView")).values()).containsExactly(view.modelView());
		assertThat(((UniformValue.OfMat4) uniforms.get("shadowProjection")).values()).containsExactly(view.projection());
	}

	@Test
	void theProjectionCoversTheDistanceThePackAsksFor() {
		float[] projection = viewOf(constants("const float shadowDistance = 64.0;")).projection();

		assertThat(projection[0]).isCloseTo(1.0F / 64.0F, within(EPSILON));
		assertThat(projection[5]).isCloseTo(1.0F / 64.0F, within(EPSILON));
	}

	@Test
	void aNonsensicalDistanceUsesTheDefault() {
		float[] projection = viewOf(constants("const float shadowDistance = -5.0;")).projection();

		assertThat(projection[0]).isCloseTo(1.0F / PackConstants.DEFAULT_SHADOW_DISTANCE, within(EPSILON));
	}

	@Test
	void thePlayerIsInsideTheMapAndFarAwayIsNot() {
		ShadowView view = viewOf(constants("const float shadowDistance = 100.0;"));
		float[] viewProjection = view.viewProjection();

		assertThat(isInsideClipSpace(MatrixMath.transform(viewProjection, 0.0F, 0.0F, 0.0F, 1.0F))).isTrue();
		assertThat(isInsideClipSpace(MatrixMath.transform(viewProjection, 20.0F, 5.0F, -20.0F, 1.0F))).isTrue();
		assertThat(isInsideClipSpace(MatrixMath.transform(viewProjection, 1000.0F, 0.0F, 0.0F, 1.0F))).isFalse();
		assertThat(isInsideClipSpace(MatrixMath.transform(viewProjection, 0.0F, 0.0F, 1000.0F, 1.0F))).isFalse();
	}

	@Test
	void aPointRelativeToTheFeetLandsWhereTheSameWorldPointRelativeToTheEyesDoes() {
		ShadowView view = viewOf(constants(""));
		float eyeHeight = 1.62F;
		// A block 3 east and 2 up from the feet is 3 east and 2 - eyeHeight up from the eyes.
		float[] fromFeet = MatrixMath.transform(view.modelViewFromFeet(eyeHeight), 3.0F, 2.0F, 0.0F, 1.0F);
		float[] fromEyes = MatrixMath.transform(view.modelView(), 3.0F, 2.0F - eyeHeight, 0.0F, 1.0F);

		assertThat(fromFeet).containsExactly(fromEyes, within(EPSILON));
	}

	private static boolean isInsideClipSpace(float[] clip) {
		float w = clip[3];
		return Math.abs(clip[0]) <= w && Math.abs(clip[1]) <= w && Math.abs(clip[2]) <= w;
	}
}
