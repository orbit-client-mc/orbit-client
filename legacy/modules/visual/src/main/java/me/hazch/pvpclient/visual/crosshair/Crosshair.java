package me.hazch.pvpclient.visual.crosshair;

import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.visual.VisualOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.entity.living.player.PlayerEntity;
import org.lwjgl.opengl.GL11;

/** Draws the custom crosshair in place of vanilla's texture. */
public final class Crosshair {

	private static final float PERCENT = 100.0F;
	private static final float CHANNEL = 255.0F;
	private static final float OUTLINE_ALPHA = 0.75F;

	private Crosshair() {
	}

	public static boolean enabled() {
		return ClientConfig.get(VisualOptions.CROSSHAIR);
	}

	/** Called where vanilla draws its crosshair, with the GUI projection active; sizes are in GUI pixels. */
	public static void draw(Minecraft minecraft, int width, int height) {
		List<CrosshairShape.Rect> rects = CrosshairShape.rects(
			ClientConfig.get(VisualOptions.CROSSHAIR_STYLE), ClientConfig.get(VisualOptions.CROSSHAIR_SIZE),
			ClientConfig.get(VisualOptions.CROSSHAIR_THICKNESS), ClientConfig.get(VisualOptions.CROSSHAIR_GAP));
		float alpha = ClientConfig.get(VisualOptions.CROSSHAIR_OPACITY) / PERCENT;
		int color = ClientConfig.get(VisualOptions.CROSSHAIR_ON_PLAYER) && minecraft.targetEntity instanceof PlayerEntity
			? ClientConfig.get(VisualOptions.CROSSHAIR_PLAYER_COLOR)
			: ClientConfig.get(VisualOptions.CROSSHAIR_COLOR);

		GlStateManager.disableTexture();
		GlStateManager.enableBlend();
		GlStateManager.blendFuncSeparate(770, 771, 1, 0);
		GlStateManager.disableAlphaTest();
		GlStateManager.pushMatrix();
		GlStateManager.translatef(width / 2.0F, height / 2.0F, 0.0F);
		if (ClientConfig.get(VisualOptions.CROSSHAIR_OUTLINE)) {
			fill(CrosshairShape.outline(rects), 0.0F, 0.0F, 0.0F, OUTLINE_ALPHA * alpha);
		}
		fill(rects, channel(color, 16), channel(color, 8), channel(color, 0), alpha);
		GlStateManager.popMatrix();
		GlStateManager.enableAlphaTest();
		GlStateManager.enableTexture();
		GlStateManager.color4f(1.0F, 1.0F, 1.0F, 1.0F);
	}

	private static void fill(List<CrosshairShape.Rect> rects, float red, float green, float blue, float alpha) {
		GlStateManager.color4f(red, green, blue, alpha);
		GL11.glBegin(GL11.GL_QUADS);
		for (CrosshairShape.Rect rect : rects) {
			GL11.glVertex2f(rect.x(), rect.y() + rect.height());
			GL11.glVertex2f(rect.x() + rect.width(), rect.y() + rect.height());
			GL11.glVertex2f(rect.x() + rect.width(), rect.y());
			GL11.glVertex2f(rect.x(), rect.y());
		}
		GL11.glEnd();
	}

	private static float channel(int rgb, int shift) {
		return ((rgb >> shift) & 0xFF) / CHANNEL;
	}
}
