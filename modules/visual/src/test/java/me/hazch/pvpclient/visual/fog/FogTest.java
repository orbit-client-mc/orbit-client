package me.hazch.pvpclient.visual.fog;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class FogTest {

	@Test
	void startAndEndAreShareOfTheRenderDistance() {
		assertThat(Fog.start(128.0F, false, 50)).isEqualTo(64.0F);
		assertThat(Fog.end(128.0F, false, 50, 80)).isEqualTo(102.4F);
	}

	@Test
	void fogAlwaysEndsAfterItStarts() {
		assertThat(Fog.end(128.0F, false, 90, 40)).isGreaterThan(Fog.start(128.0F, false, 90));
	}

	@Test
	void noFogPushesBothDistancesOutOfReach() {
		assertThat(Fog.start(256.0F, true, 75)).isEqualTo(Fog.FAR);
		assertThat(Fog.end(256.0F, true, 75, 100)).isGreaterThan(Fog.FAR);
	}
}
