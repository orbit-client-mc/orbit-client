package me.hazch.pvpclient.visual.texture;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.visual.LegacyVisualOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.texture.TextureAtlas;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GLCapabilities;

/**
 * Anisotropic filtering on the block atlas (blocks and items), so floors stay sharp at a distance. It only
 * changes anything when vanilla mipmapping is on. The atlas texture is recreated on every resource reload
 * ({@link #markDirty()}), which drops the setting, so it is applied again on the next frame.
 */
public final class Anisotropy {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Visual");
	/** {@code GL_TEXTURE_MAX_ANISOTROPY} (core in 4.6, same value in the EXT and ARB extensions). */
	private static final int TEXTURE_MAX_ANISOTROPY = 0x84FE;
	private static final int MAX_TEXTURE_MAX_ANISOTROPY = 0x84FF;
	private static final float OFF = 1.0F;

	private static boolean dirty = true;
	private static int appliedTexture = -1;
	private static float appliedLevel = OFF;
	private static float gpuMax = -1.0F;

	private Anisotropy() {
	}

	/** The atlas texture was re-created. */
	public static void markDirty() {
		dirty = true;
	}

	/** Call once per frame on the render thread. */
	public static void update(Minecraft minecraft) {
		TextureAtlas atlas = minecraft.getBlocksAtlas();
		if (atlas == null) {
			return;
		}
		float max = gpuMax();
		float wanted = ClientConfig.get(LegacyVisualOptions.ANISOTROPY) && max > OFF
			? AnisotropyLevel.clamp(ClientConfig.get(LegacyVisualOptions.ANISOTROPY_LEVEL).samples(), max)
			: OFF;
		int texture = atlas.getGlId();
		if (!dirty && texture == appliedTexture && wanted == appliedLevel) {
			return;
		}
		if (max > OFF) {
			GlStateManager.bindTexture(texture);
			GL11.glTexParameterf(GL11.GL_TEXTURE_2D, TEXTURE_MAX_ANISOTROPY, wanted);
		}
		dirty = false;
		appliedTexture = texture;
		appliedLevel = wanted;
	}

	/** Highest level the GPU supports, or {@link #OFF} without the extension. */
	private static float gpuMax() {
		if (gpuMax < 0) {
			GLCapabilities caps = GL.getCapabilities();
			boolean supported = caps.OpenGL46 || caps.GL_ARB_texture_filter_anisotropic
				|| caps.GL_EXT_texture_filter_anisotropic;
			gpuMax = supported ? GL11.glGetFloat(MAX_TEXTURE_MAX_ANISOTROPY) : OFF;
			LOGGER.info("Anisotropic filtering: {}", supported ? "up to " + gpuMax + "x" : "not supported");
		}
		return gpuMax;
	}
}
