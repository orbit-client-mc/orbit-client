package me.hazch.pvpclient.pvp.movement;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MovementModesTest {

	@Test
	void aSwitchedOffCardLeavesBothKeysNormal() {
		MovementModes modes = MovementModes.effective(false, SprintMode.ALWAYS, SneakMode.TOGGLE);

		assertThat(modes).isEqualTo(new MovementModes(SprintMode.NORMAL, SneakMode.NORMAL));
	}

	@Test
	void aSwitchedOnCardUsesTheChosenModes() {
		MovementModes modes = MovementModes.effective(true, SprintMode.ALWAYS, SneakMode.TOGGLE);

		assertThat(modes).isEqualTo(new MovementModes(SprintMode.ALWAYS, SneakMode.TOGGLE));
	}

	@Test
	void anOldSneakToggleIsKeptAndSprintStaysNormal() {
		assertThat(MovementModes.fromOldToggles(false, true))
			.contains(new MovementModes(SprintMode.NORMAL, SneakMode.TOGGLE));
	}

	@Test
	void anOldSprintToggleIsKeptAndSneakStaysNormal() {
		assertThat(MovementModes.fromOldToggles(true, false))
			.contains(new MovementModes(SprintMode.TOGGLE, SneakMode.NORMAL));
	}

	@Test
	void thereIsNothingToCarryOverOnceTheOldTogglesAreOff() {
		assertThat(MovementModes.fromOldToggles(false, false)).isEmpty();
	}

	@Test
	void alwaysSprintCountsAsHeldWithoutAnyPress() {
		assertThat(SprintMode.ALWAYS.isDown(false, new ToggleKey())).isTrue();
	}

	@Test
	void toggleSprintFollowsTheLatch() {
		ToggleKey key = new ToggleKey();
		assertThat(SprintMode.TOGGLE.isDown(false, key)).isFalse();

		key.presses(1);

		assertThat(SprintMode.TOGGLE.isDown(false, key)).isTrue();
	}

	@Test
	void normalSprintOnlyCountsTheHeldKey() {
		ToggleKey key = new ToggleKey();
		key.presses(1);

		assertThat(SprintMode.NORMAL.isDown(false, key)).isFalse();
		assertThat(SprintMode.NORMAL.isDown(true, key)).isTrue();
	}
}
