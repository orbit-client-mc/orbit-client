package me.hazch.pvpclient.visual.bench;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class CameraPathTest {

	private static final float EPSILON = 1.0e-3F;

	@Test
	void aLapIsAWholeTurnAndTheHeadIsBackWhereItStarted() {
		assertThat(CameraPath.yawAt(CameraPath.LAP_TICKS) - CameraPath.yawAt(0)).isCloseTo(360.0F, within(EPSILON));
		assertThat(CameraPath.pitchAt(CameraPath.LAP_TICKS)).isCloseTo(CameraPath.pitchAt(0), within(EPSILON));
	}

	@Test
	void theYawNeverWrapsSoTheViewNeverSpinsBackBetweenTwoTicks() {
		float previous = CameraPath.yawAt(0);
		for (int tick = 1; tick < 10 * CameraPath.LAP_TICKS; tick++) {
			float yaw = CameraPath.yawAt(tick);
			assertThat(yaw - previous).as("tick %d", tick).isBetween(0.0F, 1.0F);
			previous = yaw;
		}
	}

	@Test
	void thePitchChangesLittleBetweenTwoTicksAndStaysInsideTheGameLimit() {
		float previous = CameraPath.pitchAt(0);
		for (int tick = 1; tick <= CameraPath.LAP_TICKS; tick++) {
			float pitch = CameraPath.pitchAt(tick);
			assertThat(Math.abs(pitch - previous)).as("tick %d", tick).isLessThan(1.0F);
			assertThat(pitch).isBetween(-90.0F, 90.0F);
			previous = pitch;
		}
	}

	@Test
	void theSameTickIsAlwaysTheSameView() {
		assertThat(CameraPath.yawAt(1234)).isEqualTo(CameraPath.yawAt(1234));
		assertThat(CameraPath.pitchAt(1234)).isEqualTo(CameraPath.pitchAt(1234));
	}
}
