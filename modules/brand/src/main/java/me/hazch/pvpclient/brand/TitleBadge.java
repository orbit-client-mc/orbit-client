package me.hazch.pvpclient.brand;

import java.awt.image.BufferedImage;
import java.io.IOException;

import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.texture.TextureUtil;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.client.render.vertex.DefaultVertexFormat;
import net.minecraft.client.render.vertex.Tesselator;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

/**
 * "◯rbit client" in light colours, centred in the space between the Minecraft logo and the buttons on the title
 * screen. Left out when the window is too short for it to fit there. The texture is uploaded once and kept.
 */
public final class TitleBadge {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Brand");

	static final String TEXTURE = "/assets/pvpclient-brand/textures/title_badge.png";
	/** Texture pixels per GUI pixel, as the loading screen's badge. */
	private static final int SCALE = SplashBadge.SCALE;
	/** The title screen draws the Minecraft logo 44 GUI pixels tall at y = 30. */
	private static final int LOGO_BOTTOM = 30 + 44;
	private static final int MIN_MARGIN = 2;

	private static final int GL_QUADS = 7;
	private static final int GL_SRC_ALPHA = 770;
	private static final int GL_ONE_MINUS_SRC_ALPHA = 771;

	private static int texture;
	private static int width;
	private static int height;
	private static boolean failed;

	private TitleBadge() {
	}

	/** @param buttonsTop the GUI y where the title screen's first button starts */
	public static void draw(int screenWidth, int buttonsTop) {
		if (!ensureTexture()) {
			return;
		}
		float w = width / (float) SCALE;
		float h = height / (float) SCALE;
		float room = buttonsTop - LOGO_BOTTOM;
		if (room < h + MIN_MARGIN * 2) {
			return;
		}
		float x = (screenWidth - w) / 2;
		float y = LOGO_BOTTOM + (room - h) / 2;

		GlStateManager.enableBlend();
		GlStateManager.blendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
		GlStateManager.color4f(1.0F, 1.0F, 1.0F, 1.0F);
		GlStateManager.bindTexture(texture);
		Tesselator tesselator = Tesselator.getInstance();
		BufferBuilder buffer = tesselator.getBuffer();
		buffer.begin(GL_QUADS, DefaultVertexFormat.POSITION_TEX);
		buffer.vertex(x, y + h, 0).texture(0, 1).nextVertex();
		buffer.vertex(x + w, y + h, 0).texture(1, 1).nextVertex();
		buffer.vertex(x + w, y, 0).texture(1, 0).nextVertex();
		buffer.vertex(x, y, 0).texture(0, 0).nextVertex();
		tesselator.end();
		GlStateManager.disableBlend();
	}

	private static boolean ensureTexture() {
		if (texture != 0) {
			return true;
		}
		if (failed) {
			return false;
		}
		BufferedImage image;
		try {
			image = BrandImages.read(TEXTURE);
		} catch (IOException e) {
			failed = true;
			LOGGER.warn("Could not load the title screen badge; the title screen shows without it", e);
			return false;
		}
		int id = TextureUtil.genTextures();
		TextureUtil.upload(id, image, true, true);
		// Mipmaps: the badge is drawn at a quarter of its size or less, and would shimmer without them.
		GlStateManager.bindTexture(id);
		// The upload allows no level but the full size one: without this, the mipmaps would never be sampled.
		int levels = Integer.numberOfTrailingZeros(Integer.highestOneBit(Math.max(image.getWidth(), image.getHeight())));
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, levels);
		GL11.glTexParameterf(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LOD, levels);
		GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
		width = image.getWidth();
		height = image.getHeight();
		texture = id;
		return true;
	}
}
