package me.hazch.pvpclient.hud.element;

/** Arithmetic on the {@code 0xAARRGGBB} colours of the keys. */
public final class KeyColors {

	private static final int ALPHA_MAX = 255;
	private static final int PERCENT = 100;
	private static final int RGB_MASK = 0xFFFFFF;
	private static final int CHANNEL = 0xFF;
	private static final int ALPHA_SHIFT = 24;
	private static final int CHANNEL_BITS = 8;

	private KeyColors() {
	}

	public static int withOpacity(int rgb, int percent) {
		return percent * ALPHA_MAX / PERCENT << ALPHA_SHIFT | rgb & RGB_MASK;
	}

	/** From {@code from} at amount 0 to {@code to} at amount 1, channel by channel. */
	public static int mix(int from, int to, float amount) {
		int mixed = 0;
		for (int shift = 0; shift <= ALPHA_SHIFT; shift += CHANNEL_BITS) {
			int start = from >>> shift & CHANNEL;
			int end = to >>> shift & CHANNEL;
			mixed |= Math.round(start + (end - start) * amount) << shift;
		}
		return mixed;
	}
}
