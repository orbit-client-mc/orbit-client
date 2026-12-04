package me.hazch.pvpclient.cosmetics.render;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.nio.IntBuffer;
import java.util.List;

import me.hazch.pvpclient.cosmetics.cape.CapeAnimation;
import me.hazch.pvpclient.cosmetics.cape.CapeGeometry;
import me.hazch.pvpclient.cosmetics.cape.CapeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.living.player.ClientPlayerEntity;
import net.minecraft.client.render.model.Polygon;
import net.minecraft.client.render.model.Vertex;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.platform.MemoryTracker;
import net.minecraft.client.render.texture.TextureUtil;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.client.render.vertex.Tesselator;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

/**
 * The player's own picture as a cape: one texture per frame, kept on the graphics card while in use. Render thread
 * only. Drawing creates nothing.
 */
public final class CustomCape {

	/** The vanilla cape part drops this many model pixels while sneaking. */
	private static final float SNEAKING_DROP = 2;

	private static CustomCape installed;

	private int[] textures = new int[0];
	private CapeAnimation animation;
	/** The compiled box, 0 until first drawn. The same for every picture. */
	private int box;

	public static void install(CustomCape cape) {
		installed = cape;
	}

	/** The cape to draw on {@code player} instead of the game's, or null. Only ever the local player. */
	public static CustomCape on(ClientPlayerEntity player) {
		CustomCape cape = installed;
		return cape != null && cape.textures.length > 0 && player == Minecraft.getInstance().player ? cape : null;
	}

	public void show(CapeImage image) {
		clear();
		List<BufferedImage> frames = image.frames();
		int[] uploaded = new int[frames.size()];
		// One for them all, as they share a size. The game's own upload would reserve 16 MB for each frame.
		IntBuffer pixels = MemoryTracker.createIntBuffer(frames.getFirst().getWidth() * frames.getFirst().getHeight());
		for (int i = 0; i < uploaded.length; i++) {
			uploaded[i] = upload(frames.get(i), pixels);
		}
		animation = new CapeAnimation(image.delaysMillis());
		textures = uploaded;
	}

	/**
	 * A texture of its own for an image of type {@code TYPE_INT_ARGB}, with mipmaps and clamped to its edges; free
	 * it with {@link #deleteTexture}.
	 */
	public static int texture(BufferedImage image) {
		return upload(image, MemoryTracker.createIntBuffer(image.getWidth() * image.getHeight()));
	}

	public static void deleteTexture(int texture) {
		TextureUtil.deleteTextures(texture);
	}

	public void clear() {
		for (int texture : textures) {
			deleteTexture(texture);
		}
		textures = new int[0];
		animation = null;
	}

	/** Where the game would draw its cape box, already turned and swung. */
	public void draw(boolean isSneaking, float scale) {
		if (box == 0) {
			box = compile(scale);
		}
		GlStateManager.bindTexture(textures[animation.frameAt(System.nanoTime() / 1_000_000)]);
		GlStateManager.pushMatrix();
		if (isSneaking) {
			GlStateManager.translatef(0, SNEAKING_DROP * scale, 0);
		}
		GlStateManager.callList(box);
		GlStateManager.popMatrix();
	}

	/** With mipmaps: a cape a few blocks away is far smaller than its picture, and would otherwise shimmer. */
	private static int upload(BufferedImage face, IntBuffer pixels) {
		int width = face.getWidth();
		int height = face.getHeight();
		// The reader makes every face TYPE_INT_ARGB, whose numbers can be handed over as they are.
		pixels.clear();
		pixels.put(((DataBufferInt) face.getRaster().getDataBuffer()).getData(), 0, width * height).flip();
		int texture = TextureUtil.genTextures();
		GlStateManager.bindTexture(texture);
		GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, width, height, 0, GL12.GL_BGRA,
			GL12.GL_UNSIGNED_INT_8_8_8_8_REV, pixels);
		int levels = Integer.numberOfTrailingZeros(Integer.highestOneBit(Math.max(width, height)));
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, levels);
		GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
		// To the edge, not GL_CLAMP: that one blends the black border colour into the outline of the cape.
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
		return texture;
	}

	private static int compile(float scale) {
		int list = MemoryTracker.getLists(1);
		GL11.glNewList(list, GL11.GL_COMPILE);
		BufferBuilder buffer = Tesselator.getInstance().getBuffer();
		for (List<CapeGeometry.Corner> face : CapeGeometry.faces()) {
			Vertex[] vertices = face.stream()
				.map(corner -> new Vertex(corner.x(), corner.y(), corner.z(), corner.u(), corner.v()))
				.toArray(Vertex[]::new);
			new Polygon(vertices).compile(buffer, scale);
		}
		GL11.glEndList();
		return list;
	}
}
