package me.hazch.pvpclient.window;

/**
 * The window as the player left it: the size it has with its frame, and whether it was maximized over that.
 * Sizes are kept within limits a window can have.
 */
public record WindowState(int width, int height, boolean maximized) {

	private static final int MIN_WIDTH = 320;
	private static final int MIN_HEIGHT = 240;
	private static final int MAX_SIDE = 16_384;

	public WindowState {
		width = Math.clamp(width, MIN_WIDTH, MAX_SIDE);
		height = Math.clamp(height, MIN_HEIGHT, MAX_SIDE);
	}

	/**
	 * The state after looking at the window.
	 *
	 * @param isTemporary minimized, fullscreen or borderless: none of those is the size to come back to
	 */
	public WindowState seen(boolean isMaximized, boolean isTemporary, int windowWidth, int windowHeight) {
		if (isTemporary || windowWidth <= 0 || windowHeight <= 0) {
			return this;
		}
		if (isMaximized) {
			return maximized ? this : new WindowState(width, height, true);
		}
		boolean isSame = !maximized && windowWidth == width && windowHeight == height;
		return isSame ? this : new WindowState(windowWidth, windowHeight, false);
	}
}
