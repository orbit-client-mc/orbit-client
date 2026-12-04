package me.hazch.pvpclient.visual.shaderpack.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class MatrixMathTest {

	private static final float TOLERANCE = 1.0E-4F;

	/** What gluPerspective builds, column-major. */
	private static float[] perspective(float fovDegrees, float aspect, float near, float far) {
		float f = (float) (1.0 / Math.tan(Math.toRadians(fovDegrees) / 2.0));
		float[] m = new float[16];
		m[0] = f / aspect;
		m[5] = f;
		m[10] = (far + near) / (near - far);
		m[11] = -1.0F;
		m[14] = 2.0F * far * near / (near - far);
		return m;
	}

	private static float[] multiply(float[] a, float[] b) {
		float[] out = new float[16];
		for (int column = 0; column < 4; column++) {
			for (int row = 0; row < 4; row++) {
				float sum = 0;
				for (int k = 0; k < 4; k++) {
					sum += a[k * 4 + row] * b[column * 4 + k];
				}
				out[column * 4 + row] = sum;
			}
		}
		return out;
	}

	private static void assertIdentity(float[] m) {
		float[] identity = MatrixMath.identity();
		for (int i = 0; i < 16; i++) {
			assertThat(m[i]).as("entry %d", i).isCloseTo(identity[i], within(TOLERANCE));
		}
	}

	@Test
	void theIdentityIsItsOwnInverse() {
		assertIdentity(MatrixMath.invert(MatrixMath.identity()));
	}

	@Test
	void aProjectionTimesItsInverseIsTheIdentity() {
		float[] projection = perspective(70.0F, 16.0F / 9.0F, 0.05F, 256.0F);
		assertIdentity(multiply(projection, MatrixMath.invert(projection)));
	}

	@Test
	void aRotationAndTranslationTimesItsInverseIsTheIdentity() {
		float cos = (float) Math.cos(0.7);
		float sin = (float) Math.sin(0.7);
		float[] m = {cos, 0, -sin, 0, 0, 1, 0, 0, sin, 0, cos, 0, 3.0F, -2.0F, 5.0F, 1.0F};
		assertIdentity(multiply(m, MatrixMath.invert(m)));
		assertIdentity(multiply(MatrixMath.invert(m), m));
	}

	@Test
	void aMatrixThatCannotBeInvertedGivesTheIdentity() {
		assertIdentity(MatrixMath.invert(new float[16]));
	}

	@Test
	void nearAndFarAreReadBackFromAPerspectiveProjection() {
		float[] nearFar = MatrixMath.nearFar(perspective(70.0F, 1.5F, 0.05F, 256.0F));
		assertThat(nearFar[0]).isCloseTo(0.05F, within(1.0E-4F));
		assertThat(nearFar[1]).isCloseTo(256.0F, within(0.05F));
	}

	@Test
	void anythingThatIsNotAPerspectiveGivesTheDefaults() {
		float[] ortho = MatrixMath.identity();
		assertThat(MatrixMath.nearFar(ortho)).containsExactly(MatrixMath.DEFAULT_NEAR, MatrixMath.DEFAULT_FAR);
		assertThat(MatrixMath.nearFar(new float[16])).containsExactly(MatrixMath.DEFAULT_NEAR, MatrixMath.DEFAULT_FAR);
	}
}
