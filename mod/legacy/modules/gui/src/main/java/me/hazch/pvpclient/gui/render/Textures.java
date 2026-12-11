package me.hazch.pvpclient.gui.render;

import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.render.texture.TextureUtil;

/**
 * GL textures of the screens, made once and kept for the session: solid white, a circle per corner radius and an
 * icon per size. They are small (a few KiB each). Render thread only.
 */
public final class Textures {

	private static final int SOLID_SIZE = 4;

	private static int solid = -1;
	private static final Map<Integer, Integer> CIRCLES = new HashMap<>();
	private static final Map<Long, Integer> ICONS = new HashMap<>();
	private static final Map<Long, Integer> MARKS = new HashMap<>();

	private Textures() {
	}

	public static int solid() {
		if (solid < 0) {
			int[] white = new int[SOLID_SIZE * SOLID_SIZE];
			java.util.Arrays.fill(white, 0xFFFFFFFF);
			solid = upload(white, SOLID_SIZE, SOLID_SIZE);
		}
		return solid;
	}

	public static int circle(int radius) {
		return CIRCLES.computeIfAbsent(radius, r -> upload(CircleMask.pixels(r), r * 2, r * 2));
	}

	public static int icon(Icon icon, int size) {
		long key = (long) icon.ordinal() << 32 | size;
		return ICONS.computeIfAbsent(key, k -> upload(icon.pixels(size), size, size));
	}

	public static int orbitMark(OrbitMark part, int size) {
		long key = (long) part.ordinal() << 32 | size;
		return MARKS.computeIfAbsent(key, k -> upload(part.pixels(size), size, size));
	}

	/** Linear filtering, clamped edges. */
	static int upload(int[] argb, int width, int height) {
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		image.setRGB(0, 0, width, height, argb, 0, width);
		return TextureUtil.upload(TextureUtil.genTextures(), image, true, true);
	}
}
