package me.hazch.pvpclient.performance.render.humanoid;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class SoftwareMatrixTest {

	private static final float EPS = 1.0E-5F;

	/** One vertex at (x, y, z) with uv (0.25, 0.75) and the given normal, through the matrix. */
	private static float[] place(SoftwareMatrix matrix, float x, float y, float z, float nx, float ny, float nz) {
		float[] out = new float[8];
		matrix.transform(new float[] {x, y, z, 0.25F, 0.75F, nx, ny, nz}, 0, 1, out, 0);
		return out;
	}

	private static void assertVec(float[] v, int from, float x, float y, float z) {
		assertThat(v[from]).isCloseTo(x, within(EPS));
		assertThat(v[from + 1]).isCloseTo(y, within(EPS));
		assertThat(v[from + 2]).isCloseTo(z, within(EPS));
	}

	@Test
	void identityLeavesVerticesAndTextureAlone() {
		float[] v = place(new SoftwareMatrix(), 1, 2, 3, 0, 1, 0);
		assertVec(v, 0, 1, 2, 3);
		assertThat(v[3]).isEqualTo(0.25F);
		assertThat(v[4]).isEqualTo(0.75F);
		assertVec(v, 5, 0, 1, 0);
	}

	@Test
	void translateMovesPositionsButNotNormals() {
		SoftwareMatrix m = new SoftwareMatrix();
		m.translate(10, -2, 0.5F);
		float[] v = place(m, 1, 1, 1, 1, 0, 0);
		assertVec(v, 0, 11, -1, 1.5F);
		assertVec(v, 5, 1, 0, 0);
	}

	@Test
	void rotateFollowsGlRightHandRule() {
		SoftwareMatrix m = new SoftwareMatrix();
		m.rotate(90, 0, 0, 1);
		float[] v = place(m, 1, 0, 0, 1, 0, 0);
		assertVec(v, 0, 0, 1, 0);
		assertVec(v, 5, 0, 1, 0);
	}

	@Test
	void operationsComposeOnTheRightLikeGl() {
		// glTranslate then glRotate: the rotation applies first to the vertex, then the translation
		SoftwareMatrix m = new SoftwareMatrix();
		m.translate(5, 0, 0);
		m.rotate(90, 0, 1, 0);
		float[] v = place(m, 0, 0, 1, 0, 0, 1);
		assertVec(v, 0, 6, 0, 0);
		assertVec(v, 5, 1, 0, 0);
	}

	@Test
	void unnormalisedAxisIsNormalised() {
		SoftwareMatrix a = new SoftwareMatrix();
		a.rotate(30, 0, 3, 0);
		SoftwareMatrix b = new SoftwareMatrix();
		b.rotate(30, 0, 1, 0);
		assertThat(a.copy()).containsExactly(b.copy());
	}

	@Test
	void popRestoresWhatPushSaved() {
		SoftwareMatrix m = new SoftwareMatrix();
		m.translate(1, 2, 3);
		float[] before = m.copy();
		m.push();
		m.rotate(45, 1, 0, 0);
		m.scale(2, 2, 2);
		m.pop();
		assertThat(m.copy()).containsExactly(before);
		assertThat(m.depth()).isZero();
	}

	@Test
	void scaledNormalsKeepTheirLength() {
		SoftwareMatrix m = new SoftwareMatrix();
		m.scale(0.5F, 0.5F, 0.5F);
		m.rotate(90, 0, 0, 1);
		float[] v = place(m, 2, 0, 0, 1, 0, 0);
		assertVec(v, 0, 0, 1, 0);
		assertVec(v, 5, 0, 1, 0);
	}

	@Test
	void scaleIsForgottenOnPop() {
		SoftwareMatrix m = new SoftwareMatrix();
		m.push();
		m.scale(2, 2, 2);
		m.pop();
		float[] v = place(m, 0, 0, 0, 0, 0, 0.5F);
		assertVec(v, 5, 0, 0, 0.5F);
	}

	@Test
	void resetClearsStackAndMatrix() {
		SoftwareMatrix m = new SoftwareMatrix();
		m.push();
		m.translate(3, 3, 3);
		m.reset();
		assertThat(m.depth()).isZero();
		assertVec(place(m, 1, 1, 1, 0, 0, 1), 0, 1, 1, 1);
	}

	@Test
	void unbalancedPopFails() {
		assertThatThrownBy(() -> new SoftwareMatrix().pop()).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void transformAppendsAfterTheGivenIndex() {
		SoftwareMatrix m = new SoftwareMatrix();
		float[] source = {0, 0, 0, 0, 0, 0, 1, 0, 1, 1, 1, 1, 1, 0, 1, 0};
		float[] out = new float[24];
		int end = m.transform(source, 0, 2, out, 8);
		assertThat(end).isEqualTo(24);
		assertVec(out, 16, 1, 1, 1);
	}
}
