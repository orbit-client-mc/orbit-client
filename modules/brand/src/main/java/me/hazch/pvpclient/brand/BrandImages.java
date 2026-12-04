package me.hazch.pvpclient.brand;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;

import javax.imageio.ImageIO;

/**
 * The brand images shipped in this module's jar ({@code tools/GenerateBrandAssets.java} draws them).
 */
final class BrandImages {

	private BrandImages() {
	}

	/** @throws IOException when the image is missing or not a PNG */
	static BufferedImage read(String path) throws IOException {
		try (InputStream in = BrandImages.class.getResourceAsStream(path)) {
			if (in == null) {
				throw new IOException("Brand image not found: " + path);
			}
			BufferedImage image = ImageIO.read(in);
			if (image == null) {
				throw new IOException("Brand image is not a readable PNG: " + path);
			}
			return image;
		}
	}

	/** Direct, flipped buffer of RGBA bytes, top row first: the layout {@code Display.setIcon} expects. */
	static ByteBuffer rgba(BufferedImage image) {
		int width = image.getWidth();
		int height = image.getHeight();
		int[] argb = image.getRGB(0, 0, width, height, null, 0, width);
		ByteBuffer buffer = ByteBuffer.allocateDirect(argb.length * 4);
		for (int pixel : argb) {
			buffer.put((byte) (pixel >> 16)).put((byte) (pixel >> 8)).put((byte) pixel).put((byte) (pixel >>> 24));
		}
		return buffer.flip();
	}
}
