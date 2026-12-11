package me.hazch.pvpclient.visual.freelook;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class FreelookStateTest {

	private final FreelookState state = new FreelookState();

	@Test
	void holdStartsAtThePlayersViewAndEndsOnRelease() {
		assertThat(hold(true)).isEqualTo(FreelookState.Change.STARTED);
		assertThat(state.active()).isTrue();
		assertThat(state.yaw()).isEqualTo(30.0F);
		assertThat(state.pitch()).isEqualTo(10.0F);
		assertThat(hold(true)).isEqualTo(FreelookState.Change.NONE);
		assertThat(hold(false)).isEqualTo(FreelookState.Change.STOPPED);
		assertThat(state.active()).isFalse();
	}

	@Test
	void toggleSurvivesReleaseAndEndsOnTheNextPress() {
		assertThat(toggle(true)).isEqualTo(FreelookState.Change.STARTED);
		assertThat(toggle(true)).isEqualTo(FreelookState.Change.NONE);
		assertThat(toggle(false)).isEqualTo(FreelookState.Change.NONE);
		assertThat(state.active()).isTrue();
		assertThat(toggle(true)).isEqualTo(FreelookState.Change.STOPPED);
		assertThat(state.active()).isFalse();
	}

	@Test
	void turningMovesOnlyTheCameraLikeTheGameTurnsThePlayer() {
		hold(true);

		assertThat(state.turn(100.0F, 20.0F, false)).isTrue();

		assertThat(state.yaw()).isEqualTo(45.0F);
		assertThat(state.pitch()).isEqualTo(7.0F);
	}

	@Test
	void theVerticalAxisCanBeInverted() {
		hold(true);

		state.turn(0.0F, 20.0F, true);

		assertThat(state.pitch()).isEqualTo(13.0F);
	}

	@Test
	void yawTurnsAllTheWayAroundButPitchStopsAtStraightUpAndDown() {
		hold(true);

		state.turn(4000.0F, 10_000.0F, false);
		assertThat(state.yaw()).isEqualTo(630.0F);
		assertThat(state.pitch()).isEqualTo(-90.0F);

		state.turn(0.0F, -10_000.0F, false);
		assertThat(state.pitch()).isEqualTo(90.0F);
	}

	@Test
	void turningWhileInactiveIsLeftToTheGame() {
		assertThat(state.turn(100.0F, 20.0F, false)).isFalse();
	}

	@Test
	void whenNoLongerAllowedItStopsAndTheKeyMustBePressedAgain() {
		hold(true);

		assertThat(update(true, false, FreelookMode.HOLD)).isEqualTo(FreelookState.Change.STOPPED);
		assertThat(hold(true)).isEqualTo(FreelookState.Change.NONE);
		assertThat(state.active()).isFalse();
		hold(false);
		assertThat(hold(true)).isEqualTo(FreelookState.Change.STARTED);
	}

	@Test
	void aPressWhileNotAllowedStartsNothingLater() {
		assertThat(update(true, false, FreelookMode.TOGGLE)).isEqualTo(FreelookState.Change.NONE);
		assertThat(toggle(true)).isEqualTo(FreelookState.Change.NONE);
	}

	@Test
	void eachStartTakesTheViewOfThatMoment() {
		hold(true);
		state.turn(100.0F, 20.0F, false);
		hold(false);

		state.update(true, true, FreelookMode.HOLD, -80.0F, -5.0F);

		assertThat(state.yaw()).isEqualTo(-80.0F);
		assertThat(state.pitch()).isEqualTo(-5.0F);
	}

	private FreelookState.Change hold(boolean keyDown) {
		return update(keyDown, true, FreelookMode.HOLD);
	}

	private FreelookState.Change toggle(boolean keyDown) {
		return update(keyDown, true, FreelookMode.TOGGLE);
	}

	private FreelookState.Change update(boolean keyDown, boolean allowed, FreelookMode mode) {
		return state.update(keyDown, allowed, mode, 30.0F, 10.0F);
	}
}
