package me.hazch.pvpclient.cosmetics.render;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;

import me.hazch.pvpclient.cosmetics.list.BadgeKind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.texture.DynamicTexture;
import net.minecraft.client.render.texture.TextureUtil;
import net.minecraft.resource.Identifier;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

/**
 * The icon of each kind, read from this module's jar and made a texture the first time it is needed. Render thread
 * only; once made, asking for one creates nothing.
 */
public final class BadgeIcons {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Cosmetics");
	private static final String FOLDER = "/assets/pvpclient-cosmetics/icon/";
	/**
	 * Samples one mipmap level finer than the GPU would pick. Its own choice, blended with the next one down, left a
	 * 14 to 28 px icon soft and grey beside the hard-edged text; this comes close to averaging the full image.
	 */
	private static final float SHARPNESS_BIAS = -1.0F;

	private final Map<BadgeKind, Identifier> textures = new EnumMap<>(BadgeKind.class);
	private final Set<BadgeKind> broken = EnumSet.noneOf(BadgeKind.class);

	/** Null when the icon cannot be loaded. */
	public Identifier of(BadgeKind kind) {
		Identifier texture = textures.get(kind);
		if (texture != null || broken.contains(kind)) {
			return texture;
		}
		try {
			texture = register("pvpclient_badge_" + kind.id(), read(FOLDER + kind.id() + ".png"));
			textures.put(kind, texture);
		} catch (IOException e) {
			broken.add(kind);
			LOGGER.error("Could not load the {} badge icon", kind.id(), e);
		}
		return texture;
	}

	/** The image is larger than it is ever drawn: smoothed, with mipmaps, so its curves neither jag nor shimmer. */
	private static Identifier register(String name, BufferedImage image) {
		DynamicTexture texture = new DynamicTexture(image);
		Identifier id = Minecraft.getInstance().getTextureManager().register(name, texture);
		TextureUtil.upload(texture.getGlId(), image, true, true);
		GlStateManager.bindTexture(texture.getGlId());
		// The upload allows no level but the full size one: without this, the mipmaps would never be sampled.
		int levels = Integer.numberOfTrailingZeros(Integer.highestOneBit(Math.max(image.getWidth(), image.getHeight())));
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, levels);
		GL11.glTexParameterf(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LOD, levels);
		GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
		GL11.glTexParameterf(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_LOD_BIAS, SHARPNESS_BIAS);
		return id;
	}

	private static BufferedImage read(String path) throws IOException {
		try (InputStream in = BadgeIcons.class.getResourceAsStream(path)) {
			BufferedImage image = in == null ? null : ImageIO.read(in);
			if (image == null) {
				throw new IOException("Missing or unreadable image: " + path);
			}
			return image;
		}
	}
}
