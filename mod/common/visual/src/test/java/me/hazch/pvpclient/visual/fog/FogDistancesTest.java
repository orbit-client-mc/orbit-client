package me.hazch.pvpclient.visual.fog;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class FogDistancesTest {

	@Test
	void startAndEndAreShareOfTheRenderDistance() {
		assertThat(FogDistances.start(128.0F, false, 50)).isEqualTo(64.0F);
		assertThat(FogDistances.end(128.0F, false, 50, 80)).isEqualTo(102.4F);
	}

	@Test
	void fogAlwaysEndsAfterItStarts() {
		assertThat(FogDistances.end(128.0F, false, 90, 40)).isGreaterThan(FogDistances.start(128.0F, false, 90));
	}

	@Test
	void noFogPushesBothDistancesOutOfReach() {
		assertThat(FogDistances.start(256.0F, true, 75)).isEqualTo(FogDistances.FAR);
		assertThat(FogDistances.end(256.0F, true, 75, 100)).isGreaterThan(FogDistances.FAR);
	}
}
