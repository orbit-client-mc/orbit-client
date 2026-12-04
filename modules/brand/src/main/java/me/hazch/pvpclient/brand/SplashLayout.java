package me.hazch.pvpclient.brand;

/**
 * Where the animated loading screen draws the turning mark and the "orbit client" wordmark, in framebuffer
 * pixels, and how far the mark has turned. Pure, so it is unit tested.
 *
 * @param scale like Minecraft's automatic GUI scale: 1 per 320×240 that fits
 */
record SplashLayout(int scale, double markCentreX, double markCentreY, double markSize, double wordmarkX,
	double wordmarkY, double wordmarkWidth, double wordmarkHeight) {

	/** One full turn of the mark, so the moon goes once around the ring. */
	static final long PERIOD_NANOS = 1_400_000_000L;
	static final long FADE_NANOS = 250_000_000L;

	/** Mark size and the gap under it, in GUI pixels. */
	private static final int MARK_GUI_PX = 56;
	private static final int GAP_GUI_PX = 14;
	/** The wordmark texture has 4 pixels per GUI pixel. */
	private static final int WORDMARK_TEXELS_PER_GUI_PX = 4;

	static SplashLayout of(int width, int height, int wordmarkTexWidth, int wordmarkTexHeight) {
		int scale = Math.max(1, Math.min(width / 320, height / 240));
		double markSize = MARK_GUI_PX * scale;
		double gap = GAP_GUI_PX * scale;
		double wordWidth = wordmarkTexWidth * scale / (double) WORDMARK_TEXELS_PER_GUI_PX;
		double wordHeight = wordmarkTexHeight * scale / (double) WORDMARK_TEXELS_PER_GUI_PX;
		double top = (height - (markSize + gap + wordHeight)) / 2;
		double centreX = width / 2.0;
		return new SplashLayout(scale, centreX, top + markSize / 2, markSize, centreX - wordWidth / 2,
			top + markSize + gap, wordWidth, wordHeight);
	}

	/** Degrees clockwise (on a y-down screen) after {@code elapsedNanos}. */
	static double angle(long elapsedNanos) {
		return (elapsedNanos % PERIOD_NANOS) * 360.0 / PERIOD_NANOS;
	}

	/** Opacity while fading in. */
	static float alpha(long elapsedNanos) {
		return (float) Math.min(1.0, elapsedNanos / (double) FADE_NANOS);
	}
}
