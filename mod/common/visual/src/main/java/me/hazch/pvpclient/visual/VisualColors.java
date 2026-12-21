package me.hazch.pvpclient.visual;

/** Colours of the visual features as the modern renderers take them: one {@code 0xAARRGGBB} int. */
public final class VisualColors {

	/** Opacities are stored as percentages. */
	public static final int PERCENT = 100;
	private static final int MAX_CHANNEL = 255;
	private static final int RGB = 0xFFFFFF;
	private static final int ALPHA_SHIFT = 24;

	private VisualColors() {
	}

	/** {@code rgb} (alpha bits ignored) with an opacity in percent, clamped to 0..100. */
	public static int argb(int rgb, int opacityPercent) {
		int percent = Math.clamp(opacityPercent, 0, PERCENT);
		int alpha = Math.round(percent * MAX_CHANNEL / (float) PERCENT);
		return alpha << ALPHA_SHIFT | rgb & RGB;
	}
}
