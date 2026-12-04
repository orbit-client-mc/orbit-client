package me.hazch.pvpclient.performance.text;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.performance.PerformanceOptions;
import net.minecraft.client.render.platform.GlStateManager;

/**
 * Draws the chat's lines together. Vanilla draws each visible line as its background, then its shadow and its text,
 * about two draw calls per line; here the text of all lines waits until the line loop is over and is drawn once.
 *
 * <p>Same picture: the backgrounds are still drawn as the loop goes, the text goes on top after them, and a line's text
 * only ever overlapped the backgrounds of the lines drawn before it, so the order of what covers what does not change.
 * Render thread only.
 */
public final class ChatBatch {

	private ChatBatch() {
	}

	/** Start of the line loop, matrix already set for the chat. */
	public static void begin() {
		if (ClientConfig.get(PerformanceOptions.BATCHED_TEXT) && ClientConfig.get(PerformanceOptions.BATCHED_CHAT)) {
			GlyphBatch.INSTANCE.defer();
		}
	}

	/**
	 * End of the line loop, before the matrix changes again. Vanilla leaves blending and the alpha test off after each
	 * line, so they are switched on for the text it never got to draw, then off again as vanilla leaves them.
	 */
	public static void end() {
		GlyphBatch batch = GlyphBatch.INSTANCE;
		if (!batch.isDeferred()) {
			return;
		}
		if (batch.hasPending()) {
			GlStateManager.enableAlphaTest();
			GlStateManager.enableBlend();
			batch.endDeferred();
			GlStateManager.disableAlphaTest();
			GlStateManager.disableBlend();
		} else {
			batch.endDeferred();
		}
	}
}
