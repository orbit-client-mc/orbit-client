package me.hazch.pvpclient.window;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class BorderlessSwitchTest {

	private static final class RecordingWindow implements BorderlessSwitch.Window {

		private final List<String> calls = new ArrayList<>();
		private boolean accepts = true;

		@Override
		public boolean enterBorderless() {
			calls.add("enter");
			return accepts;
		}

		@Override
		public void restore() {
			calls.add("restore");
		}
	}

	private final RecordingWindow window = new RecordingWindow();
	private final BorderlessSwitch borderless = new BorderlessSwitch(window);

	@Test
	void entersOnceWhileWanted() {
		borderless.update(true, false);
		borderless.update(true, false);

		assertThat(window.calls).containsExactly("enter");
	}

	@Test
	void restoresWhenSwitchedOff() {
		borderless.update(true, false);

		borderless.update(false, false);

		assertThat(window.calls).containsExactly("enter", "restore");
	}

	@Test
	void doesNothingWhileInFullscreen() {
		borderless.update(true, true);

		assertThat(window.calls).isEmpty();
	}

	@Test
	void restoresBeforeFullscreenAndEntersAgainAfterwards() {
		borderless.update(true, false);
		borderless.leave();
		borderless.update(true, true);

		borderless.update(true, false);

		assertThat(window.calls).containsExactly("enter", "restore", "enter");
	}

	@Test
	void leavingWhenNotBorderlessDoesNothing() {
		borderless.leave();

		assertThat(window.calls).isEmpty();
	}

	@Test
	void aWindowThatRefusesIsNotAskedAgainUntilSwitchedOffAndOn() {
		window.accepts = false;
		borderless.update(true, false);
		borderless.update(true, false);
		borderless.update(false, false);

		borderless.update(true, false);

		assertThat(window.calls).containsExactly("enter", "enter");
	}
}
