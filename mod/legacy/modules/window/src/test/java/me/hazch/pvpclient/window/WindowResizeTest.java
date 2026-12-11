package me.hazch.pvpclient.window;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class WindowResizeTest {

	@Test
	void followsTheWindowWhenAnEarlierPollSwallowedTheResizeFlag() {
		assertThat(WindowResize.isPending(false, 2560, 1369, 854, 480)).isTrue();
	}

	@Test
	void noticesAChangeInOnlyOneDimension() {
		assertThat(WindowResize.isPending(false, 855, 480, 854, 480)).isTrue();
		assertThat(WindowResize.isPending(false, 854, 481, 854, 480)).isTrue();
	}

	@Test
	void keepsTheWindowsOwnFlag() {
		assertThat(WindowResize.isPending(true, 854, 480, 854, 480)).isTrue();
	}

	@Test
	void ignoresAWindowWithoutASize() {
		// The game keeps its own size at 1 or more, so comparing with 0 would never settle.
		assertThat(WindowResize.isPending(false, 0, 480, 854, 480)).isFalse();
		assertThat(WindowResize.isPending(false, 854, 0, 854, 480)).isFalse();
	}

	@Test
	void doesNothingWhenTheGameAlreadyMatchesTheWindow() {
		assertThat(WindowResize.isPending(false, 854, 480, 854, 480)).isFalse();
	}
}
