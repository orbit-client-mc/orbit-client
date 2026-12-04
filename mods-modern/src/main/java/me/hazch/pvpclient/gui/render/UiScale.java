package me.hazch.pvpclient.gui.render;

/**
 * Size of one design pixel in screen pixels. The screens are drawn in real pixels (crisp at any GUI scale) and
 * sized for a {@value #DESIGN_HEIGHT} px tall window, growing in quarter steps on bigger ones.
 */
public final class UiScale {

	static final int DESIGN_HEIGHT = 800;
	static final float MIN = 1.0F;
	static final float MAX = 3.0F;
	private static final float STEPS = 4.0F;

	private UiScale() {
	}

	public static float of(int framebufferHeight) {
		float raw = framebufferHeight / (float) DESIGN_HEIGHT;
		float stepped = Math.round(raw * STEPS) / STEPS;
		return Math.max(MIN, Math.min(MAX, stepped));
	}
}
