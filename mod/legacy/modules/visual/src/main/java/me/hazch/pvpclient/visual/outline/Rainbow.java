package me.hazch.pvpclient.visual.outline;

import java.awt.Color;

/** A colour that goes round the hue wheel once per period. */
public final class Rainbow {

	private static final float FULL_SATURATION = 1.0F;
	private static final float FULL_BRIGHTNESS = 1.0F;

	private Rainbow() {
	}

	/** @return 0xRRGGBB at {@code nanos} for a rainbow that repeats every {@code periodNanos} */
	public static int rgb(long nanos, long periodNanos) {
		float hue = (float) Math.floorMod(nanos, periodNanos) / periodNanos;
		return Color.HSBtoRGB(hue, FULL_SATURATION, FULL_BRIGHTNESS) & 0xFFFFFF;
	}
}
