package me.hazch.pvpclient.visual.post;

import static org.assertj.core.api.Assertions.assertThat;

import net.minecraft.util.math.Box;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

/** What the shadow map's view takes as in view, for the entities that may cast a shadow into it. */
class ShadowCullerTest {

	/** A view of 20 blocks wide and high, from 50 blocks in front of the eyes to 50 behind them, looking down the z axis. */
	private static ShadowCuller around(double eyeX, double eyeY, double eyeZ, float margin) {
		float[] viewProjection = new float[16];
		new Matrix4f().ortho(-10.0F, 10.0F, -10.0F, 10.0F, -50.0F, 50.0F).get(viewProjection);
		return new ShadowCuller(viewProjection, eyeX, eyeY, eyeZ, margin);
	}

	@Test
	void aBoxAtTheEyesIsInView() {
		assertThat(around(0, 0, 0, 0.0F).isVisible(new Box(-0.5, -0.5, -0.5, 0.5, 0.5, 0.5))).isTrue();
	}

	@Test
	void aBoxBeyondTheEdgesOfTheViewIsNot() {
		ShadowCuller view = around(0, 0, 0, 0.0F);

		assertThat(view.isVisible(new Box(30, 0, 0, 31, 1, 1))).isFalse();
		assertThat(view.isVisible(new Box(0, -40, 0, 1, -39, 1))).isFalse();
		assertThat(view.isVisible(new Box(0, 0, 80, 1, 1, 81))).isFalse();
	}

	@Test
	void positionsAreMeasuredFromTheEyesAndNotFromTheOriginOfTheWorld() {
		ShadowCuller view = around(1000, 64, -2000, 0.0F);

		assertThat(view.isVisible(new Box(1000, 64, -2000, 1001, 65, -1999))).isTrue();
		assertThat(view.isVisible(new Box(0, 0, 0, 1, 1, 1))).isFalse();
	}

	@Test
	void aBoxJustOutsideIsInViewWhenTheMarginReachesIt() {
		Box justOutside = new Box(10.5, 0, 0, 11.5, 1, 1);

		assertThat(around(0, 0, 0, 0.0F).isVisible(justOutside)).isFalse();
		assertThat(around(0, 0, 0, 1.0F).isVisible(justOutside)).isTrue();
	}
}
