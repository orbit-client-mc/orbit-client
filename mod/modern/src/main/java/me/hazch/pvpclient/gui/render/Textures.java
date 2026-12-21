package me.hazch.pvpclient.gui.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Textures of the screens, made once and kept for the session: solid white, a circle per corner radius and an
 * icon per size. They are small (a few KiB each). Render thread only.
 */
public final class Textures {

	private static final int SOLID_SIZE = 4;

	private static int solid = -1;
	private static final Map<Integer, Integer> CIRCLES = new HashMap<>();
	private static final Map<Long, Integer> ICONS = new HashMap<>();
	private static final Map<Long, Integer> MARKS = new HashMap<>();
	/** Every uploaded texture; its position is the handle the screens draw with. */
	private static final List<Image> IMAGES = new ArrayList<>();
	/** The handles of textures made elsewhere, by the name the game knows them by. */
	private static final Map<Identifier, Integer> EXTERNAL = new HashMap<>();

	/** An uploaded texture, by the name the game knows it by, and its size. */
	record Image(Identifier id, int width, int height) {
	}

	/** Linear filtering and clamped edges, instead of the hard pixels of a plain dynamic texture. */
	private static final class SmoothTexture extends DynamicTexture {
		SmoothTexture(Supplier<String> label, NativeImage pixels) {
			super(label, pixels);
			sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
		}
	}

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

	/**
	 * A handle for a texture its owner registered with the game under {@code id} and may replace, at another size too:
	 * asked again for the same id, the same handle comes back, drawing at the new size.
	 */
	public static int external(Identifier id, int width, int height) {
		Image image = new Image(id, width, height);
		Integer known = EXTERNAL.get(id);
		if (known != null) {
			IMAGES.set(known, image);
			return known;
		}
		int handle = IMAGES.size();
		IMAGES.add(image);
		EXTERNAL.put(id, handle);
		return handle;
	}

	static Image image(int handle) {
		return IMAGES.get(handle);
	}

	/** Linear filtering, clamped edges. */
	static int upload(int[] argb, int width, int height) {
		NativeImage pixels = new NativeImage(width, height, false);
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				pixels.setPixel(x, y, argb[y * width + x]);
			}
		}
		int handle = IMAGES.size();
		Identifier id = Identifier.fromNamespaceAndPath("pvpclient", "ui/" + handle);
		Minecraft.getInstance().getTextureManager().register(id, new SmoothTexture(id::toString, pixels));
		IMAGES.add(new Image(id, width, height));
		return handle;
	}
}
