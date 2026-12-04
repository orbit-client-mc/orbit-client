package me.hazch.pvpclient.gui.screen;

import io.github.moehreag.legacylwjgl3.api.PreeditAwareWidget;

/**
 * Asks for typed characters while one of the client's screens is open: {@link #start} from {@code init} and
 * {@link #stop} from {@code removed}.
 *
 * <p>The game's window is SDL's (legacy-lwjgl3), which delivers typed characters only while something has asked
 * for them, as vanilla text fields do when focused. A screen that does not ask still gets key codes (Escape,
 * Backspace, shortcuts) but no characters.
 */
public final class TextInput implements PreeditAwareWidget {

	/** Where an input method shows its candidate window, in screen coordinates: near the top left corner. */
	private static final int CANDIDATES_X = 8;
	private static final int CANDIDATES_Y = 8;
	private static final int LINE_HEIGHT = 9;

	public void start() {
		onFocusUpdate(true);
	}

	public void stop() {
		onFocusUpdate(false);
	}

	@Override
	public int getCursorX() {
		return CANDIDATES_X;
	}

	@Override
	public int getCursorY() {
		return CANDIDATES_Y;
	}

	@Override
	public int getInputHeight() {
		return LINE_HEIGHT;
	}
}
