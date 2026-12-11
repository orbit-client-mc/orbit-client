package me.hazch.pvpclient.font;

import net.minecraft.client.render.platform.GlStateManager;

/**
 * Blending for smooth text. The game draws much of its text with blending off, which turns every soft edge solid.
 * Follows the game's blend switch so as to put it back as it was, without asking GL on every string. Render thread
 * only.
 */
public final class TextBlend {

	private static final int SRC_ALPHA = 770;
	private static final int ONE_MINUS_SRC_ALPHA = 771;
	private static final int ONE = 1;
	private static final int ZERO = 0;
	/** The game's alpha test: with blending off, anything over this shows solid. */
	private static final float ALPHA_TEST = 0.1F;

	private static boolean isOn;

	private TextBlend() {
	}

	/** Called when the game switches blending. */
	public static void switched(boolean on) {
		isOn = on;
	}

	/**
	 * The alpha to blend with for text the game was going to draw with {@code alpha} and blending off, so that it
	 * looks as opaque as it did.
	 */
	public static float opaque(float alpha) {
		return alpha > ALPHA_TEST ? 1.0F : alpha;
	}

	/** Turns blending on if it is off; true when it did, and {@link #turnOff()} is then due. */
	public static boolean turnOn() {
		if (isOn) {
			return false;
		}
		GlStateManager.enableBlend();
		GlStateManager.blendFuncSeparate(SRC_ALPHA, ONE_MINUS_SRC_ALPHA, ONE, ZERO);
		return true;
	}

	public static void turnOff() {
		GlStateManager.disableBlend();
	}
}
