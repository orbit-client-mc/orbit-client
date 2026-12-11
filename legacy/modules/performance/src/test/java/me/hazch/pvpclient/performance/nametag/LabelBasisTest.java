package me.hazch.pvpclient.performance.nametag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class LabelBasisTest {

	private static final float EPS = 1e-5F;

	/** Reference: the 3x3 part of vanilla's GL matrix stack, Ry(-yaw) · Rx(pitch) · S(-s, -s, s), applied to v. */
	private static float[] vanilla(float yaw, float pitch, float s, float x, float y) {
		double a = Math.toRadians(-yaw);
		double b = Math.toRadians(pitch);
		double[][] ry = {{Math.cos(a), 0, Math.sin(a)}, {0, 1, 0}, {-Math.sin(a), 0, Math.cos(a)}};
		double[][] rx = {{1, 0, 0}, {0, Math.cos(b), -Math.sin(b)}, {0, Math.sin(b), Math.cos(b)}};
		double[] scaled = {-s * x, -s * y, 0};
		double[] afterX = multiply(rx, scaled);
		double[] world = multiply(ry, afterX);
		return new float[] {(float) world[0], (float) world[1], (float) world[2]};
	}

	private static double[] multiply(double[][] m, double[] v) {
		double[] out = new double[3];
		for (int row = 0; row < 3; row++) {
			out[row] = m[row][0] * v[0] + m[row][1] * v[1] + m[row][2] * v[2];
		}
		return out;
	}

	private static float[] basis(LabelBasis basis, float x, float y) {
		return new float[] {
			x * basis.xAxisX() + y * basis.yAxisX(),
			x * basis.xAxisY() + y * basis.yAxisY(),
			x * basis.xAxisZ() + y * basis.yAxisZ()
		};
	}

	@Test
	void matchesVanillaMatrixStackForAnyCameraAngle() {
		float[][] angles = {{0, 0}, {90, 0}, {-135, 30}, {37.5F, -80}, {180, 89.9F}, {271, -12}};
		float[][] points = {{1, 0}, {0, 1}, {-20, 8}, {13.5F, -1}};
		for (float[] angle : angles) {
			LabelBasis basis = LabelBasis.of(angle[0], angle[1], LabelBasis.SCALE);
			for (float[] p : points) {
				assertThat(basis(basis, p[0], p[1]))
					.as("yaw %s pitch %s point (%s, %s)", angle[0], angle[1], p[0], p[1])
					.containsExactly(vanilla(angle[0], angle[1], LabelBasis.SCALE, p[0], p[1]), within(EPS));
			}
		}
	}

	@Test
	void textGoesDownTheScreenWhenYGrows() {
		LabelBasis level = LabelBasis.of(0, 0, LabelBasis.SCALE);

		assertThat(level.yAxisY()).isNegative();
		assertThat(level.xAxisY()).isZero();
	}
}
