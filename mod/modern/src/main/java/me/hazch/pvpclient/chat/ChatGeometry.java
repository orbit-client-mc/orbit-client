package me.hazch.pvpclient.chat;

/**
 * Where the open chat draws its lines, to find the one under the pointer. Follows the game's own layout: everything
 * scaled by the chat scale and indented a few pixels, the lowest row (the newest line) a fixed margin above the
 * bottom of the screen, and each row as wide as the line background.
 *
 * @param screenHeight the screen's height in GUI pixels
 * @param scale        the chat scale setting
 * @param width        the chat width in GUI pixels, before scaling
 * @param lineHeight   one row, line spacing included, in scaled pixels
 * @param linesPerPage how many rows the open chat shows
 * @param scroll       how many lines the reader has scrolled up
 * @param lineCount    how many drawn lines the chat holds
 */
public record ChatGeometry(int screenHeight, double scale, int width, int lineHeight, int linesPerPage, int scroll,
		int lineCount) {

	/** No line under the pointer. */
	public static final int NONE = -1;
	private static final int BOTTOM_MARGIN = 40;
	private static final int INDENT = 4;
	/** How far past the text width the line background reaches. */
	private static final int BACKGROUND_OVERHANG = 8;

	/** The index among the drawn lines (0 is the newest) of the row at {@code x}, {@code y} in GUI pixels. */
	public int lineAt(double x, double y) {
		if (lineHeight <= 0 || scale <= 0) {
			return NONE;
		}
		double localX = x / scale - INDENT;
		double localY = y / scale;
		int bottom = (int) Math.floor((screenHeight - BOTTOM_MARGIN) / scale);
		int right = (int) Math.ceil(width / scale) + BACKGROUND_OVERHANG;
		if (localX < -INDENT || localX >= right || localY >= bottom) {
			return NONE;
		}
		int row = (int) Math.floor((bottom - localY) / lineHeight);
		int shown = Math.min(lineCount - scroll, linesPerPage);
		return row < shown ? row + scroll : NONE;
	}
}
