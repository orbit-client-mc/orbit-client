package me.hazch.pvpclient.brand;

import java.awt.image.BufferedImage;
import java.io.IOException;

import net.minecraft.client.Minecraft;
import net.minecraft.client.render.Window;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.texture.TextureUtil;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.client.render.vertex.DefaultVertexFormat;
import net.minecraft.client.render.vertex.Tesselator;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * "orbit client", small and centred under Mojang's logo on the white loading screen. Drawn once into the same
 * frame as the logo; the texture is freed right after.
 */
public final class SplashBadge {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Brand");

	static final String TEXTURE = "/assets/pvpclient-brand/textures/splash_badge.png";
	/** Texture pixels per GUI pixel. */
	static final int SCALE = 4;
	/** Mojang's wordmark ends about 20 GUI pixels below the screen's centre; the badge sits a little under it. */
	private static final float TOP_BELOW_CENTRE = 30;

	private static final int GL_QUADS = 7;
	private static final int GL_SRC_ALPHA = 770;
	private static final int GL_ONE_MINUS_SRC_ALPHA = 771;

	private SplashBadge() {
	}

	public static void draw(Minecraft minecraft) {
		BufferedImage image;
		try {
			image = BrandImages.read(TEXTURE);
		} catch (IOException e) {
			LOGGER.warn("Could not load the loading screen badge; showing Mojang's logo alone", e);
			return;
		}
		Window window = new Window(minecraft);
		float width = image.getWidth() / (float) SCALE;
		float height = image.getHeight() / (float) SCALE;
		float x = (window.getWidth() - width) / 2;
		float y = window.getHeight() / 2f + TOP_BELOW_CENTRE;

		int texture = TextureUtil.genTextures();
		try {
			TextureUtil.upload(texture, image, true, true);
			GlStateManager.enableBlend();
			GlStateManager.blendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
			GlStateManager.color4f(1.0F, 1.0F, 1.0F, 1.0F);
			GlStateManager.bindTexture(texture);
			Tesselator tesselator = Tesselator.getInstance();
			BufferBuilder buffer = tesselator.getBuffer();
			buffer.begin(GL_QUADS, DefaultVertexFormat.POSITION_TEX);
			buffer.vertex(x, y + height, 0).texture(0, 1).nextVertex();
			buffer.vertex(x + width, y + height, 0).texture(1, 1).nextVertex();
			buffer.vertex(x + width, y, 0).texture(1, 0).nextVertex();
			buffer.vertex(x, y, 0).texture(0, 0).nextVertex();
			tesselator.end();
			GlStateManager.disableBlend();
		} finally {
			TextureUtil.deleteTextures(texture);
		}
	}
}
