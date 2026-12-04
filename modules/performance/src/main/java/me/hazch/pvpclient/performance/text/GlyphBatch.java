package me.hazch.pvpclient.performance.text;

import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.client.render.vertex.DefaultVertexFormat;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.client.render.vertex.VertexFormat;
import net.minecraft.resource.Identifier;

/**
 * Collects the glyphs of one {@code TextRenderer#drawLayer} call and draws them in as few calls as possible.
 * It has its own {@link Tesselator}, so text drawn while someone else is filling the shared one is safe.
 * Render thread only.
 *
 * <p>While a {@link Sink} captures, glyphs and the underline and strikethrough lines go to it (with their colour)
 * instead of being drawn: name tags use this
 * to collect the text of every label of a frame and draw all of it at once.
 *
 * <p>While <em>deferred</em> (the chat), the glyphs of many strings pile up, each vertex with its own colour, and are
 * drawn together by {@link #endDeferred()}: the colour changes between a shadow and its text, and between lines, no
 * longer end a batch.
 */
public final class GlyphBatch {

	/** Receives captured glyphs and lines; the glyph is only valid during the call. */
	public interface Sink {
		void glyph(Identifier texture, GlyphQuads.Glyph glyph, float red, float green, float blue);

		/** One corner of an untextured underline or strikethrough quad, in text space, four per quad in order. */
		void lineVertex(float x, float y, float red, float green, float blue);
	}

	public static final GlyphBatch INSTANCE = new GlyphBatch();

	private static final int GL_QUADS = 7;
	private static final int INITIAL_BUFFER_BYTES = 1 << 16;

	private final Tesselator tesselator = new Tesselator(INITIAL_BUFFER_BYTES);
	/** Glyphs of a normal layer, drawn in the GL colour. */
	private final GlyphVertices plain = new GlyphVertices(false);
	/** Glyphs of a deferred batch, each vertex with its colour. */
	private final GlyphVertices colored = new GlyphVertices(true);
	private final GlyphVertices.Sink plainSink = (data, length, count) -> draw(DefaultVertexFormat.POSITION_TEX, data, length);
	private final GlyphVertices.Sink coloredSink = (data, length, count) -> draw(DefaultVertexFormat.POSITION_TEX_COLOR, data, length);
	private Identifier boundTexture;
	private boolean building;
	private Sink sink;
	private boolean deferred;
	/** Texture of the pending glyphs of a deferred batch; it is bound again right before they are drawn. */
	private Identifier pendingTexture;
	private TextureManager pendingTextures;

	private GlyphBatch() {
	}

	/** Start of a layer: whatever was bound before is unknown, so the next glyph binds its page again. */
	public void begin() {
		if (deferred) {
			return;
		}
		flush();
		boundTexture = null;
	}

	/** Glyphs drawn until {@link #endDeferred()} pile up, with their colours, to be drawn together. */
	public void defer() {
		flush();
		boundTexture = null;
		pendingTexture = null;
		deferred = true;
	}

	public boolean isDeferred() {
		return deferred;
	}

	/** Whether glyphs wait to be drawn. */
	public boolean hasPending() {
		return building;
	}

	/** Draws what piled up and goes back to one draw per layer. */
	public void endDeferred() {
		flush();
		deferred = false;
		boundTexture = null;
		pendingTexture = null;
		pendingTextures = null;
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

	/** While capturing: a corner of an underline or strikethrough, see {@link Sink#lineVertex}. */
	public void addLineVertex(float x, float y, float red, float green, float blue) {
		sink.lineVertex(x, y, red, green, blue);
	}

	public void add(Identifier texture, TextureManager textureManager, GlyphQuads.Glyph glyph,
		float red, float green, float blue, float alpha) {
		if (glyph.isEmpty()) {
			return;
		}
		if (sink != null) {
			sink.glyph(texture, glyph, red, green, blue);
			return;
		}
		if (deferred) {
			addDeferred(texture, textureManager, glyph, red, green, blue, alpha);
			return;
		}
		if (texture != boundTexture) {
			flush();
			textureManager.bind(texture);
			boundTexture = texture;
		}
		plain.add(glyph.vertices());
		building = true;
	}

	private void addDeferred(Identifier texture, TextureManager textureManager, GlyphQuads.Glyph glyph,
		float red, float green, float blue, float alpha) {
		if (texture != pendingTexture) {
			flush();
			pendingTexture = texture;
			pendingTextures = textureManager;
		}
		colored.add(glyph.vertices(), GlyphVertices.packColor(
			GlyphColor.toByte(red), GlyphColor.toByte(green), GlyphColor.toByte(blue), GlyphColor.toByte(alpha)));
		building = true;
	}

	/** Draws pending glyphs; called before any colour or GL state change and at the end of a layer. */
	public void flush() {
		if (building) {
			building = false;
			if (deferred) {
				pendingTextures.bind(pendingTexture);
			}
			plain.drainTo(plainSink);
			colored.drainTo(coloredSink);
		}
	}

	private void draw(VertexFormat format, int[] data, int length) {
		BufferBuilder buffer = tesselator.getBuffer();
		buffer.begin(GL_QUADS, format);
		BulkVertices.put(buffer, data, length, format.getIntSize());
		tesselator.end();
	}

	/** The flush for a colour change or the end of a layer, which a deferred batch does not need: vertices keep their colour. */
	public void flushUnlessDeferred() {
		if (!deferred) {
			flush();
		}
	}
}
