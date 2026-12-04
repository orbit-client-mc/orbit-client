package me.hazch.pvpclient.performance.text;

/** Colour channel conversion for vertices that carry their own colour instead of the GL current colour. */
public final class GlyphColor {

	private static final float MAX = 255.0F;

	private GlyphColor() {
	}

	/**
	 * The byte for a channel vanilla set as {@code byte / 255F}: rounded, not truncated, so every byte comes
	 * back as itself and a glyph keeps the colour it would have had with {@code glColor4f}.
	 */
	public static int toByte(float channel) {
		return Math.max(0, Math.min(255, Math.round(channel * MAX)));
	}
}
