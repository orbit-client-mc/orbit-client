package me.hazch.pvpclient.visual.shaderpack.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.Map;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfFloat;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfInt;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfMat4;
import org.junit.jupiter.api.Test;

class UniformsTest {

	private static float[] projection() {
		float f = (float) (1.0 / Math.tan(Math.toRadians(35.0)));
		float near = 0.05F;
		float far = 256.0F;
		float[] m = new float[16];
		m[0] = f / 1.5F;
		m[5] = f;
		m[10] = (far + near) / (near - far);
		m[11] = -1.0F;
		m[14] = 2.0F * far * near / (near - far);
		return m;
	}

	private static FrameState frame(long worldTime) {
		FrameClock clock = new FrameClock(12.5F, 0.016F, 42);
		return new FrameState(1280, 720, projection(), MatrixMath.identity(), MatrixMath.identity(), MatrixMath.identity(), clock, worldTime);
	}

	@Test
	void sizeAndAspectComeFromThePicture() {
		Map<String, UniformValue> uniforms = Uniforms.compute(frame(0));
		assertThat(uniforms).containsEntry("viewWidth", new OfFloat(1280)).containsEntry("viewHeight", new OfFloat(720));
		assertThat(((OfFloat) uniforms.get("aspectRatio")).value()).isCloseTo(1280.0F / 720.0F, within(1.0E-5F));
	}

	@Test
	void nearAndFarComeFromTheProjection() {
		Map<String, UniformValue> uniforms = Uniforms.compute(frame(0));
		assertThat(((OfFloat) uniforms.get("near")).value()).isCloseTo(0.05F, within(1.0E-4F));
		assertThat(((OfFloat) uniforms.get("far")).value()).isCloseTo(256.0F, within(0.1F));
	}

	@Test
	void theTimeCountersComeFromTheClock() {
		Map<String, UniformValue> uniforms = Uniforms.compute(frame(0));
		assertThat(uniforms).containsEntry("frameTimeCounter", new OfFloat(12.5F)).containsEntry("frameTime", new OfFloat(0.016F))
			.containsEntry("frameCounter", new OfInt(42));
	}

	@Test
	void theWorldTimeIsTheTimeOfDayAndTheDayIsCountedApart() {
		Map<String, UniformValue> uniforms = Uniforms.compute(frame(24_000L * 3 + 6_000L));
		assertThat(uniforms).containsEntry("worldTime", new OfInt(6_000)).containsEntry("worldDay", new OfInt(3));
	}

	@Test
	void matricesComeWithTheirInverses() {
		Map<String, UniformValue> uniforms = Uniforms.compute(frame(0));
		float[] projection = ((OfMat4) uniforms.get("gbufferProjection")).values();
		float[] inverse = ((OfMat4) uniforms.get("gbufferProjectionInverse")).values();
		assertThat(projection).containsExactly(projection());
		// (0,0) of a projection times (0,0) of its inverse is 1 for a perspective matrix.
		assertThat(projection[0] * inverse[0]).isCloseTo(1.0F, within(1.0E-4F));
		assertThat(uniforms).containsKeys("gbufferModelView", "gbufferModelViewInverse", "gbufferPreviousProjection", "gbufferPreviousModelView");
	}

	@Test
	void theFrameStateAndMatricesAreCopiedNotShared() {
		float[] projection = projection();
		FrameState state = new FrameState(1, 1, projection, MatrixMath.identity(), MatrixMath.identity(), MatrixMath.identity(),
			FrameClock.START, 0);
		projection[0] = 99.0F;
		state.projection()[1] = 99.0F;
		assertThat(state.projection()[0]).isNotEqualTo(99.0F);
		assertThat(state.projection()[1]).isNotEqualTo(99.0F);
		OfMat4 matrix = new OfMat4(MatrixMath.identity());
		matrix.values()[0] = 5.0F;
		assertThat(matrix.values()[0]).isEqualTo(1.0F);
	}

	@Test
	void aMatrixNeedsSixteenValues() {
		assertThatThrownBy(() -> new OfMat4(new float[9])).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new FrameState(1, 1, new float[4], MatrixMath.identity(), MatrixMath.identity(), MatrixMath.identity(),
			FrameClock.START, 0)).isInstanceOf(IllegalArgumentException.class);
	}
}
