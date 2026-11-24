package me.hazch.pvpclient.performance.nametag;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.performance.PerformanceOptions;
import me.hazch.pvpclient.performance.text.GlyphBatch;
import me.hazch.pvpclient.performance.text.GlyphQuads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.platform.GLX;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.entity.Entity;
import net.minecraft.resource.Identifier;
import org.lwjgl.opengl.GL11;

/**
 * Name tags and floating holograms, all drawn at the end of the entity pass instead of one by one. Vanilla
 * draws each label with its own matrix push, a background draw and two text draws (one seen through walls, one
 * depth-tested), changing GL state around every one of them. Labels all face the camera the same way
 * ({@link LabelBasis}), so their vertices are placed in world space on the CPU and the frame's labels go out in
 * three passes: backgrounds, see-through text, depth-tested text. Same GL state, colours and lightmap as
 * vanilla. Render thread only.
 */
public final class NameTagBatch {

	public static final NameTagBatch INSTANCE = new NameTagBatch();

	private static final int OPAQUE = 255;
	/** Vanilla draws the background with {@code color(0, 0, 0, 0.25F)}, stored as {@code (int) (0.25F * 255)}. */
	private static final int BACKGROUND_ALPHA = 63;
	/** Vanilla's see-through text colour 553648127 is white at alpha 0x20. */
	private static final int SEE_THROUGH_ALPHA = 0x20;
	private static final int GL_GREATER = 516;
	private static final float ALPHA_CUTOFF = 0.1F;
	private static final String DEADMAU5 = "deadmau5";
	private static final int DEADMAU5_OFFSET = -10;

	private final LabelVertices backgrounds = new LabelVertices();
	/** Glyph vertices per font page; lists whose page is unused this frame are recycled. */
	private final List<Identifier> pages = new ArrayList<>();
	private final List<LabelVertices> pageGlyphs = new ArrayList<>();

	private boolean open;
	private LabelBasis basis;
	private int lightU;
	private int lightV;

	/** Label being captured. */
	private float originX;
	private float originY;
	private float originZ;
	private final GlyphBatch.Sink sink = this::addGlyph;

	private NameTagBatch() {
	}

	/** Start of the entity pass. Anything left over from an interrupted frame is dropped. */
	public void open() {
		clear();
		open = ClientConfig.get(PerformanceOptions.BATCHED_NAME_TAGS) && ClientConfig.get(PerformanceOptions.BATCHED_TEXT);
	}

	/** The entity render dispatcher sets the lightmap coordinates of each entity before drawing it. */
	public void setLight(float u, float v) {
		lightU = (int) u;
		lightV = (int) v;
	}

	/**
	 * Queues a label for the end of the pass.
	 *
	 * @return false when the vanilla path must draw it (outside the entity pass, batching off, or formatting the
	 *         batch cannot reproduce)
	 */
	public boolean add(Entity entity, String name, double dx, double dy, double dz, int distance,
			EntityRenderDispatcher dispatcher, TextRenderer textRenderer) {
		if (!open || GlyphBatch.INSTANCE.isCapturing() || !LabelText.canBatch(name)) {
			return false;
		}
		if (entity.squaredDistanceTo(dispatcher.camera) > (double) distance * distance) {
			return true;
		}
		if (basis == null) {
			basis = LabelBasis.of(dispatcher.cameraYaw, dispatcher.cameraPitch, LabelBasis.SCALE);
		}
		originX = (float) dx;
		originY = (float) dy + entity.height + 0.5F;
		originZ = (float) dz;
		int offset = DEADMAU5.equals(name) ? DEADMAU5_OFFSET : 0;
		int width = textRenderer.getWidth(name);
		int half = width / 2;

		addBackgroundVertex(-half - 1, -1 + offset);
		addBackgroundVertex(-half - 1, 8 + offset);
		addBackgroundVertex(half + 1, 8 + offset);
		addBackgroundVertex(half + 1, -1 + offset);

		GlyphBatch.INSTANCE.capture(sink);
		try {
			textRenderer.draw(name, -width / 2, offset, -1);
		} finally {
			GlyphBatch.INSTANCE.endCapture();
			GlStateManager.color4f(1.0F, 1.0F, 1.0F, 1.0F);
		}
		return true;
	}

	/** End of the entity pass: draws every queued label. */
	public void flush() {
		open = false;
		if (backgrounds.isEmpty()) {
			clear();
			return;
		}
		Minecraft.getInstance().profiler.push("pvpclient_nametags");
		try {
			GlStateManager.disableLighting();
			GlStateManager.depthMask(false);
			GlStateManager.disableDepthTest();
			GlStateManager.enableBlend();
			GlStateManager.blendFuncSeparate(770, 771, 1, 0);

			GlStateManager.disableTexture();
			draw(backgrounds);
			GlStateManager.enableTexture();

			GlStateManager.enableAlphaTest();
			GlStateManager.alphaFunc(GL_GREATER, ALPHA_CUTOFF);
			drawText(SEE_THROUGH_ALPHA);
			GlStateManager.enableDepthTest();
			GlStateManager.depthMask(true);
			drawText(OPAQUE);

			GlStateManager.enableLighting();
			GlStateManager.disableBlend();
			GlStateManager.color4f(1.0F, 1.0F, 1.0F, 1.0F);
		} finally {
			clear();
			Minecraft.getInstance().profiler.pop();
		}
	}

	private void addBackgroundVertex(float x, float y) {
		backgrounds.add(
			originX + x * basis.xAxisX() + y * basis.yAxisX(),
			originY + x * basis.xAxisY() + y * basis.yAxisY(),
			originZ + x * basis.xAxisZ() + y * basis.yAxisZ(),
			0.0F, 0.0F, 0, 0, 0, BACKGROUND_ALPHA, lightU, lightV);
	}

	private void addGlyph(Identifier texture, GlyphQuads.Glyph glyph, float red, float green, float blue) {
		LabelVertices out = page(texture);
		int r = Math.round(red * 255.0F);
		int g = Math.round(green * 255.0F);
		int b = Math.round(blue * 255.0F);
		float[] v = glyph.vertices();
		for (int i = 0; i < v.length; i += 4) {
			float x = v[i];
			float y = v[i + 1];
			out.add(
				originX + x * basis.xAxisX() + y * basis.yAxisX(),
				originY + x * basis.xAxisY() + y * basis.yAxisY(),
				originZ + x * basis.xAxisZ() + y * basis.yAxisZ(),
				v[i + 2], v[i + 3], r, g, b, OPAQUE, lightU, lightV);
		}
	}

	private LabelVertices page(Identifier texture) {
		for (int i = 0; i < pages.size(); i++) {
			if (pages.get(i) == texture) {
				return pageGlyphs.get(i);
			}
		}
		for (int i = 0; i < pages.size(); i++) {
			if (pageGlyphs.get(i).isEmpty()) {
				pages.set(i, texture);
				return pageGlyphs.get(i);
			}
		}
		pages.add(texture);
		LabelVertices vertices = new LabelVertices();
		pageGlyphs.add(vertices);
		return vertices;
	}

	private void drawText(int alpha) {
		TextureManager textures = Minecraft.getInstance().getTextureManager();
		for (int p = 0; p < pages.size(); p++) {
			LabelVertices glyphs = pageGlyphs.get(p);
			if (glyphs.isEmpty()) {
				continue;
			}
			glyphs.setAlpha(alpha);
			textures.bind(pages.get(p));
			draw(glyphs);
		}
	}

	/** Client-array draw, as vanilla's {@code BufferUploader} does for the particle format. */
	private static void draw(LabelVertices vertices) {
		ByteBuffer data = vertices.buffer();
		data.position(0);
		GL11.glVertexPointer(3, GL11.GL_FLOAT, LabelVertices.STRIDE, data);
		GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
		data.position(LabelVertices.TEXTURE_OFFSET);
		GL11.glTexCoordPointer(2, GL11.GL_FLOAT, LabelVertices.STRIDE, data);
		GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
		data.position(LabelVertices.COLOR_OFFSET);
		GL11.glColorPointer(4, GL11.GL_UNSIGNED_BYTE, LabelVertices.STRIDE, data);
		GL11.glEnableClientState(GL11.GL_COLOR_ARRAY);
		GLX.clientActiveTexture(GLX.GL_TEXTURE1);
		data.position(LabelVertices.LIGHT_OFFSET);
		GL11.glTexCoordPointer(2, GL11.GL_SHORT, LabelVertices.STRIDE, data);
		GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
		GLX.clientActiveTexture(GLX.GL_TEXTURE0);

		GL11.glDrawArrays(GL11.GL_QUADS, 0, vertices.count());

		GL11.glDisableClientState(GL11.GL_VERTEX_ARRAY);
		GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
		GL11.glDisableClientState(GL11.GL_COLOR_ARRAY);
		GLX.clientActiveTexture(GLX.GL_TEXTURE1);
		GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
		GLX.clientActiveTexture(GLX.GL_TEXTURE0);
		GlStateManager.clearColor();
		data.position(0);
	}

	private void clear() {
		backgrounds.clear();
		for (LabelVertices glyphs : pageGlyphs) {
			glyphs.clear();
		}
		basis = null;
	}
}
