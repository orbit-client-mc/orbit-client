package me.hazch.pvpclient.window;

import java.util.Objects;

/** When the window goes borderless and when it goes back. */
final class BorderlessSwitch {

	/** The window operations; implemented over SDL. */
	interface Window {

		/** Removes the frame and covers the monitor; false when it could not. */
		boolean enterBorderless();

		/** Puts the frame, size and position back. */
		void restore();
	}

	private final Window window;
	private boolean borderless;
	private boolean refused;

	BorderlessSwitch(Window window) {
		this.window = Objects.requireNonNull(window, "window");
	}

	/** Fullscreen wins: while it is on, nothing is done. */
	void update(boolean wanted, boolean fullscreen) {
		if (!wanted) {
			refused = false;
			leave();
		} else if (!fullscreen && !borderless && !refused) {
			borderless = window.enterBorderless();
			refused = !borderless;
		}
	}

	/** Goes back to the normal window if it is borderless. */
	void leave() {
		if (borderless) {
			borderless = false;
			window.restore();
		}
	}
}
