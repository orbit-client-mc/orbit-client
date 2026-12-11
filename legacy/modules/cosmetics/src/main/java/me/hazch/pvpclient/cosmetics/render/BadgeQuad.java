package me.hazch.pvpclient.cosmetics.render;

import me.hazch.pvpclient.core.render.LabelBadges;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.client.render.vertex.DefaultVertexFormat;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.resource.Identifier;

/** One icon drawn at text coordinates, with whatever matrix and blending the text around it is using. */
public final class BadgeQuad {

	private static final int QUADS = 7;
	private static final int WHITE = 255;

	private BadgeQuad() {
	}

	/** @param argb the colour of the text beside it; only how see-through it is counts */
	public static void draw(Identifier texture, float left, float top, int argb) {
		// As the text renderer does: a colour without alpha means fully visible.
		int alpha = (argb & 0xFC000000) == 0 ? WHITE : argb >>> 24;
		float right = left + LabelBadges.SIZE;
		float bottom = top + LabelBadges.SIZE;
		Minecraft.getInstance().getTextureManager().bind(texture);
		Tesselator tesselator = Tesselator.getInstance();
		BufferBuilder buffer = tesselator.getBuffer();
		buffer.begin(QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
		buffer.vertex(left, top, 0.0).texture(0.0, 0.0).color(WHITE, WHITE, WHITE, alpha).nextVertex();
		buffer.vertex(left, bottom, 0.0).texture(0.0, 1.0).color(WHITE, WHITE, WHITE, alpha).nextVertex();
		buffer.vertex(right, bottom, 0.0).texture(1.0, 1.0).color(WHITE, WHITE, WHITE, alpha).nextVertex();
		buffer.vertex(right, top, 0.0).texture(1.0, 0.0).color(WHITE, WHITE, WHITE, alpha).nextVertex();
		tesselator.end();
		GlStateManager.color4f(1.0F, 1.0F, 1.0F, 1.0F);
	}
}
