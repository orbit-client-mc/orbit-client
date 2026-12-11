package me.hazch.pvpclient.visual.outline;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.visual.VisualOptions;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.client.render.vertex.DefaultVertexFormat;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.util.math.Box;

/** The outline around the block you look at: colour, opacity, width, a colour cycle and an optional fill. */
public final class BlockOutline {

	private static final float PERCENT = 100.0F;
	private static final float CHANNEL = 255.0F;
	/** One full turn of the rainbow. */
	private static final long RAINBOW_NANOS = 4_000_000_000L;
	private static final int QUAD = 7;

	private BlockOutline() {
	}

	public static boolean enabled() {
		return ClientConfig.get(VisualOptions.OUTLINE);
	}

	/** Colour the outline is drawn with right now, 0xRRGGBB. */
	public static int color() {
		return ClientConfig.get(VisualOptions.OUTLINE_RAINBOW)
			? Rainbow.rgb(System.nanoTime(), RAINBOW_NANOS)
			: ClientConfig.get(VisualOptions.OUTLINE_COLOR);
	}

	public static float width() {
		return ClientConfig.get(VisualOptions.OUTLINE_WIDTH);
	}

	public static int outlineOpacity() {
		return ClientConfig.get(VisualOptions.OUTLINE_OPACITY);
	}

	/** Sets the current GL colour to {@code rgb} with the given opacity in percent. */
	public static void applyColor(int rgb, int opacityPercent) {
		GlStateManager.color4f(channel(rgb, 16), channel(rgb, 8), channel(rgb, 0), opacityPercent / PERCENT);
	}

	/** Translucent faces over the block, drawn after its outline; nothing when the fill is 0. */
	public static void fill(Box box) {
		int opacity = ClientConfig.get(VisualOptions.OUTLINE_FILL);
		if (opacity <= 0) {
			return;
		}
		applyColor(color(), opacity);
		Tesselator tesselator = Tesselator.getInstance();
		BufferBuilder buffer = tesselator.getBuffer();
		buffer.begin(QUAD, DefaultVertexFormat.POSITION);
		face(buffer, box.minX, box.minY, box.minZ, box.maxX, box.minY, box.minZ, box.maxX, box.minY, box.maxZ, box.minX, box.minY, box.maxZ);
		face(buffer, box.minX, box.maxY, box.minZ, box.minX, box.maxY, box.maxZ, box.maxX, box.maxY, box.maxZ, box.maxX, box.maxY, box.minZ);
		face(buffer, box.minX, box.minY, box.minZ, box.minX, box.maxY, box.minZ, box.maxX, box.maxY, box.minZ, box.maxX, box.minY, box.minZ);
		face(buffer, box.minX, box.minY, box.maxZ, box.maxX, box.minY, box.maxZ, box.maxX, box.maxY, box.maxZ, box.minX, box.maxY, box.maxZ);
		face(buffer, box.minX, box.minY, box.minZ, box.minX, box.minY, box.maxZ, box.minX, box.maxY, box.maxZ, box.minX, box.maxY, box.minZ);
		face(buffer, box.maxX, box.minY, box.minZ, box.maxX, box.maxY, box.minZ, box.maxX, box.maxY, box.maxZ, box.maxX, box.minY, box.maxZ);
		tesselator.end();
	}

	private static void face(BufferBuilder buffer, double x1, double y1, double z1, double x2, double y2, double z2,
			double x3, double y3, double z3, double x4, double y4, double z4) {
		buffer.vertex(x1, y1, z1).nextVertex();
		buffer.vertex(x2, y2, z2).nextVertex();
		buffer.vertex(x3, y3, z3).nextVertex();
		buffer.vertex(x4, y4, z4).nextVertex();
	}

	private static float channel(int rgb, int shift) {
		return ((rgb >> shift) & 0xFF) / CHANNEL;
	}
}
