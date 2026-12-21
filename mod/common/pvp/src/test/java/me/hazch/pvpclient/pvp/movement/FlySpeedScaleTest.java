package me.hazch.pvpclient.pvp.movement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class FlySpeedScaleTest {

	private static final float VANILLA = 0.05F;

	@Test
	void aSwitchedOffCardKeepsTheGamesSpeed() {
		assertThat(FlySpeedScale.scaled(VANILLA, false, true, 300)).isEqualTo(VANILLA);
	}

	@Test
	void outsideCreativeAndSpectatorTheGamesSpeedIsKept() {
		assertThat(FlySpeedScale.scaled(VANILLA, true, false, 300)).isEqualTo(VANILLA);
	}

	@Test
	void theChosenPercentMultipliesTheGamesSpeed() {
		assertThat(FlySpeedScale.scaled(VANILLA, true, true, 300)).isCloseTo(0.15F, within(1.0E-6F));
	}

	@Test
	void aPercentUnderOneHundredSlowsFlightDown() {
		assertThat(FlySpeedScale.scaled(VANILLA, true, true, 50)).isCloseTo(0.025F, within(1.0E-6F));
	}

	@Test
	void boostingAFastSpeedStopsAtTheLimit() {
		// The spectator wheel goes up to 0.2; five times that would make servers pull the player back.
		assertThat(FlySpeedScale.scaled(0.2F, true, true, 500)).isEqualTo(FlySpeedScale.MAX_BOOSTED);
	}

	@Test
	void aSpeedAlreadyOverTheLimitIsNeverLoweredByABoost() {
		assertThat(FlySpeedScale.scaled(1.0F, true, true, 200)).isEqualTo(1.0F);
	}

	@Test
	void aSpeedOverTheLimitCanStillBeSlowedDown() {
		assertThat(FlySpeedScale.scaled(1.0F, true, true, 50)).isCloseTo(0.5F, within(1.0E-6F));
	}
}
