package me.hazch.pvpclient.cosmetics.render;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import me.hazch.pvpclient.cosmetics.cape.CapeMipmaps;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.util.ARGB;
import org.lwjgl.system.MemoryUtil;

/**
 * A picture as a texture of its own, smoothed and with mipmaps, clamped to its edges: a cape a few blocks away is far
 * smaller than its picture, and would otherwise shimmer; repeating edges would blend the opposite border into the
 * outline. Render thread only.
 */
public final class CapeTexture extends AbstractTexture {

	private static final int BYTES_PER_PIXEL = 4;

	private final int width;
	private final int height;

	/** @param image any type; the reader makes cape faces {@code TYPE_INT_ARGB}, whose numbers are read as they are */
	public CapeTexture(String label, BufferedImage image) {
		width = image.getWidth();
		height = image.getHeight();
		int levels = CapeMipmaps.levels(width, height);
		GpuDevice device = RenderSystem.getDevice();
		texture = device.createTexture(() -> label, GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
			GpuFormat.RGBA8_UNORM, width, height, 1, levels);
		textureView = device.createTextureView(texture);
		sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR, true);
		upload(pixelsOf(image), levels);
	}

	public int width() {
		return width;
	}

	public int height() {
		return height;
	}

	private void upload(int[] argb, int levels) {
		ByteBuffer bytes = MemoryUtil.memAlloc(width * height * BYTES_PER_PIXEL).order(ByteOrder.LITTLE_ENDIAN);
		try {
			CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
			int[] level = argb;
			for (int i = 0; i < levels; i++) {
				int levelWidth = CapeMipmaps.side(width, i);
				int levelHeight = CapeMipmaps.side(height, i);
				if (i > 0) {
					level = CapeMipmaps.half(level, CapeMipmaps.side(width, i - 1), CapeMipmaps.side(height, i - 1));
				}
				fill(bytes, level, levelWidth * levelHeight);
				// The texture takes a copy at once, as it does from the game's own images, which are freed right after.
				encoder.writeToTexture(texture, bytes, i, 0, 0, 0, levelWidth, levelHeight);
			}
		} finally {
			MemoryUtil.memFree(bytes);
		}
	}

	/** Bytes in the order red, green, blue, alpha: a little-endian int of them is ABGR. */
	private static void fill(ByteBuffer bytes, int[] argb, int count) {
		bytes.clear();
		IntBuffer ints = bytes.asIntBuffer();
		for (int i = 0; i < count; i++) {
			ints.put(ARGB.toABGR(argb[i]));
		}
		bytes.limit(count * BYTES_PER_PIXEL);
	}

	private static int[] pixelsOf(BufferedImage image) {
		if (image.getType() == BufferedImage.TYPE_INT_ARGB) {
			return ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
		}
		return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
	}
}
