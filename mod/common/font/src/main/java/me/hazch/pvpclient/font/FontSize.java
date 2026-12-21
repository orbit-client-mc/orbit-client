package me.hazch.pvpclient.font;

/**
 * How big to draw a font so that its capitals have the height {@link FontOptions#SIZE} asks for, whatever the shape of
 * the font: the size option is the height of the capitals, in percent of {@value #CAP_PIXELS} GUI pixels, as in the
 * 1.8.9 client.
 */
public final class FontSize {

	/** The capitals' height at 100 %, in GUI pixels: the 1.8.9 client's 6 units of its 8-unit cell. */
	public static final int CAP_PIXELS = 6;
	/**
	 * A capital H shorter than this share of the font size is no capital to size by: real fonts have about 0.7, and a
	 * font squashed flat could otherwise come out huge.
	 */
	private static final double SMALLEST_CAP_SHARE = 0.1D;
	/** Taller than any real capital: past it the font's numbers are wrong. */
	private static final double LARGEST_CAP_SHARE = 1.5D;
	private static final double PERCENT = 100.0D;

	private FontSize() {
	}

	/**
	 * The font size, in GUI pixels per em.
	 *
	 * @param capShare    the height of the font's capital H over its em
	 * @param sizePercent the capitals' height, in percent of {@value #CAP_PIXELS} pixels
	 * @throws IllegalArgumentException when the font has no capital to size by
	 */
	public static float emPixels(double capShare, int sizePercent) {
		if (!(capShare >= SMALLEST_CAP_SHARE && capShare <= LARGEST_CAP_SHARE)) {
			throw new IllegalArgumentException("The font has no capital H to take its size from: " + capShare);
		}
		return (float) (CAP_PIXELS * sizePercent / PERCENT / capShare);
	}
}
