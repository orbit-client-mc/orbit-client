package me.hazch.pvpclient.performance.render.humanoid;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class FaceVerticesTest {

	/** A unit square in the z = 0 plane, wound as vanilla's box faces are. */
	private static final double[] SQUARE = {1, 0, 0, 0, 0, 0, 0, 1, 0, 1, 1, 0};
	private static final float[] UVS = {0.1F, 0.2F, 0.3F, 0.4F, 0.5F, 0.6F, 0.7F, 0.8F};

	@Test
	void normalIsTheCrossProductOfVanillasEdges() {
		// a = v0 - v1 = (1,0,0), b = v2 - v1 = (0,1,0), b x a = (0,0,-1)
		float[] out = new float[32];
		FaceVertices.write(SQUARE, UVS, false, 1.0F, out, 0);
		for (int v = 0; v < 4; v++) {
			assertThat(new float[] {out[v * 8 + 5], out[v * 8 + 6], out[v * 8 + 7]}).containsExactly(0, 0, -1);
		}
	}

	@Test
	void flippedFaceNegatesTheNormal() {
		float[] out = new float[32];
		FaceVertices.write(SQUARE, UVS, true, 1.0F, out, 0);
		assertThat(out[7]).isEqualTo(1.0F);
	}

	@Test
	void positionsAreScaledAndTextureKept() {
		float[] out = new float[32];
		int end = FaceVertices.write(SQUARE, UVS, false, 0.0625F, out, 0);
		assertThat(end).isEqualTo(32);
		assertThat(new float[] {out[24], out[25], out[26], out[27], out[28]}).containsExactly(0.0625F, 0.0625F, 0, 0.7F, 0.8F);
	}

	@Test
	void obliqueNormalsTruncateToZeroLikeVanillasBytePacking() {
		// a face tilted 45 degrees: each component is about 0.707, (int) 0.707 * 127 = 0
		double[] tilted = {1, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1};
		float[] out = new float[32];
		FaceVertices.write(tilted, UVS, false, 1.0F, out, 0);
		assertThat(new float[] {out[5], out[6], out[7]}).containsExactly(0, 0, 0);
	}

	@Test
	void degenerateFaceGetsAZeroNormal() {
		double[] line = {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0};
		float[] out = new float[32];
		FaceVertices.write(line, UVS, false, 1.0F, out, 0);
		assertThat(new float[] {out[5], out[6], out[7]}).containsExactly(0, 0, 0);
	}

	@Test
	void packedMatchesBufferBuilderNormal() {
		assertThat(FaceVertices.packed(1.0F)).isEqualTo((byte) 127);
		assertThat(FaceVertices.packed(-1.0F)).isEqualTo((byte) -127);
		assertThat(FaceVertices.packed(0.999F)).isEqualTo((byte) 0);
	}
}
