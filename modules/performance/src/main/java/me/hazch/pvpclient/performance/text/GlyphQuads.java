package me.hazch.pvpclient.performance.text;

/**
 * Vanilla 1.8.9 glyph geometry, as quads instead of one {@code glBegin(GL_TRIANGLE_STRIP)} per character.
 * The numbers are the same as {@code TextRenderer#drawBasicGlyph} and {@code #drawUnicodeGlyph} so batched
 * text is pixel-identical; only the vertex order changes (strip TL, BL, TR, BR becomes quad TL, BL, BR, TR).
 */
public final class GlyphQuads {

	private static final float CELL_HEIGHT = 7.99F;
	private static final float ASCII_ATLAS = 128.0F;
	private static final float UNICODE_ATLAS = 256.0F;
	private static final float UNICODE_CELL_HEIGHT = 15.98F;

	/**
	 * Reusable output: 4 vertices of {x, y, u, v} in quad order and how far the cursor moves. Text is drawn
	 * per character every frame, so one instance is refilled instead of allocating per glyph; render thread
	 * only, and its contents are only valid until the next fill.
	 */
	public static final class Glyph {
		private final float[] vertices = new float[16];
		private float advance;
		private boolean empty;

		public float[] vertices() {
			return vertices;
		}

		public float advance() {
			return advance;
		}

		public boolean isEmpty() {
			return empty;
		}
	}

	private GlyphQuads() {
	}

	public static Glyph basic(Glyph out, int index, int charWidth, boolean italic, float x, float y) {
		int u = index % 16 * 8;
		int v = index / 16 * 8;
		int shear = italic ? 1 : 0;
		float right = charWidth - 0.01F - 1.0F;
		return quad(out,
			x + shear, y, u / ASCII_ATLAS, v / ASCII_ATLAS,
			x - shear, y + CELL_HEIGHT, u / ASCII_ATLAS, (v + CELL_HEIGHT) / ASCII_ATLAS,
			x + right + shear, y, (u + right) / ASCII_ATLAS, v / ASCII_ATLAS,
			x + right - shear, y + CELL_HEIGHT, (u + right) / ASCII_ATLAS, (v + CELL_HEIGHT) / ASCII_ATLAS,
			charWidth
		);
	}

	/** @param packedSize the raw {@code glyph_sizes.bin} byte (vanilla promotes it to int the same way) */
	public static Glyph unicode(Glyph out, char chr, byte packedSize, boolean italic, float x, float y) {
		if (packedSize == 0) {
			out.empty = true;
			out.advance = 0.0F;
			return out;
		}
		float start = packedSize >>> 4;
		float end = (packedSize & 15) + 1;
		float u = chr % 16 * 16 + start;
		float v = (chr & 255) / 16 * 16;
		float width = end - start - 0.02F;
		float shear = italic ? 1.0F : 0.0F;
		return quad(out,
			x + shear, y, u / UNICODE_ATLAS, v / UNICODE_ATLAS,
			x - shear, y + CELL_HEIGHT, u / UNICODE_ATLAS, (v + UNICODE_CELL_HEIGHT) / UNICODE_ATLAS,
			x + width / 2.0F + shear, y, (u + width) / UNICODE_ATLAS, v / UNICODE_ATLAS,
			x + width / 2.0F - shear, y + CELL_HEIGHT, (u + width) / UNICODE_ATLAS, (v + UNICODE_CELL_HEIGHT) / UNICODE_ATLAS,
			(end - start) / 2.0F + 1.0F
		);
	}

	public static int unicodePage(char chr) {
		return chr / 256;
	}

	/** Takes the four vertices in vanilla strip order. */
	private static Glyph quad(Glyph out,
		float x0, float y0, float u0, float v0,
		float x1, float y1, float u1, float v1,
		float x2, float y2, float u2, float v2,
		float x3, float y3, float u3, float v3,
		float advance
	) {
		float[] v = out.vertices;
		v[0] = x0; v[1] = y0; v[2] = u0; v[3] = v0;
		v[4] = x1; v[5] = y1; v[6] = u1; v[7] = v1;
		v[8] = x3; v[9] = y3; v[10] = u3; v[11] = v3;
		v[12] = x2; v[13] = y2; v[14] = u2; v[15] = v2;
		out.advance = advance;
		out.empty = false;
		return out;
	}
}
