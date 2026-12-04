package me.hazch.pvpclient.performance.text;

import java.util.Arrays;

/**
 * Glyph quads packed as the ints {@code BufferBuilder} would hold for {@code POSITION_TEX} (x, y, z, u, v) or
 * {@code POSITION_TEX_COLOR} (the same plus the colour's four bytes), so a whole batch goes into the buffer in one copy.
 * {@code BufferBuilder} walks its vertex format element by element for every value it writes; for text, a few hundred
 * glyphs a frame, that costs far more than the drawing (measured: 370 us against 9 us for 2400 glyphs). Same bits as
 * vanilla's writes, so the picture cannot change. Render thread only.
 */
public final class GlyphVertices {

	/** Receives the packed ints; {@code data} is only valid during the call. */
	@FunctionalInterface
	public interface Sink {
		void put(int[] data, int length, int vertexCount);
	}

	private static final int VERTICES_PER_QUAD = 4;
	private static final int FLOATS_PER_INPUT_VERTEX = 4;
	private static final int INITIAL_QUADS = 512;
	private static final int ALPHA_SHIFT = 24;
	private static final int BLUE_SHIFT = 16;
	private static final int GREEN_SHIFT = 8;
	private static final int BYTE = 0xFF;

	private final boolean colored;
	private final int intsPerVertex;
	private int[] data;
	private int length;

	/** @param colored whether each vertex carries a colour ({@code POSITION_TEX_COLOR}) or not ({@code POSITION_TEX}) */
	public GlyphVertices(boolean colored) {
		this.colored = colored;
		this.intsPerVertex = colored ? 6 : 5;
		this.data = new int[INITIAL_QUADS * VERTICES_PER_QUAD * intsPerVertex];
	}

	/** The colour bytes as one int in the buffer's native little-endian order: red first. */
	public static int packColor(int red, int green, int blue, int alpha) {
		return (red & BYTE) | (green & BYTE) << GREEN_SHIFT | (blue & BYTE) << BLUE_SHIFT | (alpha & BYTE) << ALPHA_SHIFT;
	}

	public int intsPerVertex() {
		return intsPerVertex;
	}

	/** Adds a quad of an uncoloured batch: 16 floats, {x, y, u, v} per vertex as {@link GlyphQuads.Glyph} holds them. */
	public void add(float[] quad) {
		if (colored) {
			throw new IllegalStateException("this batch needs a colour per vertex");
		}
		ensure(VERTICES_PER_QUAD * intsPerVertex);
		int at = length;
		for (int i = 0; i < VERTICES_PER_QUAD * FLOATS_PER_INPUT_VERTEX; i += FLOATS_PER_INPUT_VERTEX) {
			at = position(quad, i, at);
		}
		length = at;
	}

	/** Adds a quad of a coloured batch, every vertex in {@code packedColor} (see {@link #packColor}). */
	public void add(float[] quad, int packedColor) {
		if (!colored) {
			throw new IllegalStateException("this batch has no colour per vertex");
		}
		ensure(VERTICES_PER_QUAD * intsPerVertex);
		int[] out = data;
		int at = length;
		for (int i = 0; i < VERTICES_PER_QUAD * FLOATS_PER_INPUT_VERTEX; i += FLOATS_PER_INPUT_VERTEX) {
			at = position(quad, i, at);
			out[at++] = packedColor;
		}
		length = at;
	}

	public boolean isEmpty() {
		return length == 0;
	}

	public int vertexCount() {
		return length / intsPerVertex;
	}

	/** Hands everything to {@code sink} and empties the batch. */
	public void drainTo(Sink sink) {
		if (length == 0) {
			return;
		}
		int count = vertexCount();
		int ints = length;
		length = 0;
		sink.put(data, ints, count);
	}

	public void clear() {
		length = 0;
	}

	/** Position as {@code vertex(x, y, 0.0)} stores it (float of a double sum, so the same float) and the texture. */
	private int position(float[] quad, int i, int at) {
		int[] out = data;
		out[at] = Float.floatToRawIntBits(quad[i]);
		out[at + 1] = Float.floatToRawIntBits(quad[i + 1]);
		out[at + 2] = Float.floatToRawIntBits(0.0F);
		out[at + 3] = Float.floatToRawIntBits(quad[i + 2]);
		out[at + 4] = Float.floatToRawIntBits(quad[i + 3]);
		return at + 5;
	}

	private void ensure(int more) {
		if (length + more > data.length) {
			data = Arrays.copyOf(data, Math.max(data.length * 2, length + more));
		}
	}
}
