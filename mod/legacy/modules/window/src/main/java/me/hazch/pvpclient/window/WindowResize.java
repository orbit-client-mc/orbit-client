package me.hazch.pvpclient.window;

/**
 * Whether the game has to take the window's new size. The SDL window only flags a resize until it next reads its
 * events, and the client reads them more than once a frame (fresh input), so the flag can be gone before the game
 * looks. A window maximized while loading stayed that way: the game drawn at the old size, black around it. The
 * sizes themselves are not lost, so they are compared too.
 */
public final class WindowResize {

	private WindowResize() {
	}

	/** @param flagged what the window itself says about a resize since it last read its events */
	public static boolean isPending(boolean flagged, int windowWidth, int windowHeight, int gameWidth,
			int gameHeight) {
		boolean hasSize = windowWidth > 0 && windowHeight > 0;
		return flagged || hasSize && (windowWidth != gameWidth || windowHeight != gameHeight);
	}
}
