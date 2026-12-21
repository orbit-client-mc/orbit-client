package me.hazch.pvpclient.visual.text;

import java.util.BitSet;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.visual.LegacyVisualOptions;
import net.minecraft.resource.Identifier;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Smooth minification for the font pages. Vanilla samples them with nearest filtering, so text drawn smaller
 * than its texels (a label far away) shimmers and loses strokes. With mipmaps and a linear minification filter
 * it stays readable. Magnification stays nearest, so text drawn at the usual GUI scales is pixel for pixel what
 * it was. Applied the first time a page is bound, and again after a reload or a change of the setting.
 */
public final class FontFilter {

	private static final String FONT_PATH = "textures/font/";

	/** Texture ids whose minification filter is currently the smooth one; every other font page is vanilla. */
	private static final BitSet smoothed = new BitSet();

	private FontFilter() {
	}

	/** A texture was just bound; {@code glId} is the one bound to {@code GL_TEXTURE_2D}. */
	public static void onBind(Identifier location, int glId) {
		if (glId < 0 || !location.getPath().startsWith(FONT_PATH)) {
			return;
		}
		boolean wanted = ClientConfig.get(LegacyVisualOptions.LEGIBLE_LABELS) && ClientConfig.get(LegacyVisualOptions.FONT_SMOOTH);
		if (wanted == smoothed.get(glId)) {
			return;
		}
		apply(wanted);
		smoothed.set(glId, wanted);
	}

	/** The textures are rebuilt on a reload, which gives them vanilla filters again. */
	public static void reset() {
		smoothed.clear();
	}

	/** A texture was closed; its id may come back for another one, with vanilla filters. */
	public static void forget(int glId) {
		if (glId >= 0) {
			smoothed.clear(glId);
		}
	}

	private static void apply(boolean smooth) {
		if (smooth) {
			GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
		} else {
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
		}
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
	}
}
