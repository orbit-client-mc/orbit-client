package me.hazch.pvpclient.brand;

import java.io.IOException;
import java.io.InputStream;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.ReloadableTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * The "orbit client" badge, read from this mod's jar and not through the resource packs: the loading screen shows it
 * while the packs themselves are still loading (as the game does with Mojang's logo). Smoothed, since it is drawn at
 * a quarter of its size or less.
 */
final class BadgeTexture extends ReloadableTexture {

	static final Identifier ID = Identifier.fromNamespaceAndPath("pvpclient-brand", "textures/title_badge.png");
	private static final String PATH = "/assets/pvpclient-brand/textures/title_badge.png";
	private static final TextureMetadataSection SMOOTH = new TextureMetadataSection(true, true, MipmapStrategy.AUTO, 0.0F);

	/** Zero until loaded. Written where the textures load (a reload does it off the render thread), read while drawing. */
	private static volatile int width;
	private static volatile int height;

	BadgeTexture() {
		super(ID);
	}

	static int width() {
		return width;
	}

	static int height() {
		return height;
	}

	@Override
	public TextureContents loadContents(ResourceManager resourceManager) throws IOException {
		InputStream in = BadgeTexture.class.getResourceAsStream(PATH);
		if (in == null) {
			throw new IOException("Brand badge not found: " + PATH);
		}
		// Closes the stream.
		NativeImage image = NativeImage.read(in);
		width = image.getWidth();
		height = image.getHeight();
		return new TextureContents(image, SMOOTH);
	}
}
