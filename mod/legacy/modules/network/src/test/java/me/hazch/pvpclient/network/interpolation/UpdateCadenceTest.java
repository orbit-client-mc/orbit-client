package me.hazch.pvpclient.network.interpolation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class UpdateCadenceTest {

	@Test
	void startsAtOneTick() {
		UpdateCadence cadence = new UpdateCadence();

		assertThat(cadence.onUpdate(100)).isEqualTo(1);
	}

	@Test
	void followsAPlayerUpdatedEveryTick() {
		UpdateCadence cadence = new UpdateCadence();
		int ticks = 0;
		for (int tick = 0; tick < 20; tick++) {
			ticks = cadence.onUpdate(tick);
		}

		assertThat(ticks).isEqualTo(1);
	}

	@Test
	void detectsTheVanillaTwoTickCadence() {
		UpdateCadence cadence = new UpdateCadence();
		int ticks = 0;
		for (int tick = 0; tick < 20; tick += 2) {
			ticks = cadence.onUpdate(tick);
		}

		assertThat(ticks).isEqualTo(2);
	}

	@Test
	void anAlternatingCadenceCountsAsTheLongerInterval() {
		UpdateCadence cadence = new UpdateCadence();
		int tick = 0;
		int ticks = 0;
		for (int i = 0; i < 10; i++) {
			tick += i % 2 == 0 ? 1 : 2;
			ticks = cadence.onUpdate(tick);
		}

		assertThat(ticks).isEqualTo(2);
	}

	@Test
	void ignoresSilencesAndSameTickUpdates() {
		UpdateCadence cadence = new UpdateCadence();
		cadence.onUpdate(0);
		cadence.onUpdate(1);
		cadence.onUpdate(1);
		cadence.onUpdate(40);

		assertThat(cadence.onUpdate(41)).isEqualTo(1);
	}
}
