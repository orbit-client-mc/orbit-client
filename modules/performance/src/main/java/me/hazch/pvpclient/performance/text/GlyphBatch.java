package me.hazch.pvpclient.performance.text;

import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.client.render.vertex.DefaultVertexFormat;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.resource.Identifier;

/**
 * Collects the glyphs of one {@code TextRenderer#drawLayer} call and draws them in as few calls as possible.
 * It has its own {@link Tesselator}, so text drawn while someone else is filling the shared one is safe.
 * Render thread only.
 *
 * <p>While a {@link Sink} captures, glyphs go to it (with their colour) instead of being drawn: name tags use this
 * to collect the text of every label of a frame and draw all of it at once.
 */
public final class GlyphBatch {

	/** Receives captured glyphs; the glyph is only valid during the call. */
	@FunctionalInterface
	public interface Sink {
		void glyph(Identifier texture, GlyphQuads.Glyph glyph, float red, float green, float blue);
	}

	public static final GlyphBatch INSTANCE = new GlyphBatch();

	private static final int GL_QUADS = 7;
	private static final int INITIAL_BUFFER_BYTES = 1 << 16;

	private final Tesselator tesselator = new Tesselator(INITIAL_BUFFER_BYTES);
	private Identifier boundTexture;
	private boolean building;
	private Sink sink;

	private GlyphBatch() {
	}

	/** Start of a layer: whatever was bound before is unknown, so the next glyph binds its page again. */
	public void begin() {
		flush();
		boundTexture = null;
	}

	/** Glyphs drawn until {@link #endCapture} go to {@code sink} instead of the screen. */
	public void capture(Sink sink) {
		flush();
		this.sink = sink;
	}

	public void endCapture() {
		sink = null;
	}

	public boolean isCapturing() {
		return sink != null;
	}

	public void add(Identifier texture, TextureManager textureManager, GlyphQuads.Glyph glyph, float red, float green, float blue) {
		if (glyph.isEmpty()) {
			return;
		}
		if (sink != null) {
			sink.glyph(texture, glyph, red, green, blue);
			return;
		}
		if (texture != boundTexture) {
			flush();
			textureManager.bind(texture);
			boundTexture = texture;
		}
		BufferBuilder buffer = tesselator.getBuffer();
		if (!building) {
			buffer.begin(GL_QUADS, DefaultVertexFormat.POSITION_TEX);
			building = true;
		}
		float[] v = glyph.vertices();
		for (int i = 0; i < v.length; i += 4) {
			buffer.vertex(v[i], v[i + 1], 0.0).texture(v[i + 2], v[i + 3]).nextVertex();
		}
	}

	/** Draws pending glyphs; called before any colour or GL state change and at the end of a layer. */
	public void flush() {
		if (building) {
			building = false;
			tesselator.end();
		}
	}
}
