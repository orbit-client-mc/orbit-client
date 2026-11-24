package me.hazch.pvpclient.performance.text;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class GlyphQuadsTest {

	private static final float EPS = 1e-6f;

	/** Vertex {@code n} of the quad as {x, y, u, v}. */
	private static float[] vertex(GlyphQuads.Glyph glyph, int n) {
		float[] v = glyph.vertices();
		return new float[] {v[n * 4], v[n * 4 + 1], v[n * 4 + 2], v[n * 4 + 3]};
	}

	@Test
	void basicGlyphMatchesVanillaGeometryInQuadOrder() {
		// 'A' is index 65 in the ASCII page: column 1, row 4 of the 16x16 grid of 8px cells.
		GlyphQuads.Glyph glyph = GlyphQuads.basic(new GlyphQuads.Glyph(), 65, 6, false, 10f, 20f);

		float right = 6 - 0.01f - 1f;
		assertThat(glyph.advance()).isEqualTo(6f);
		// Vanilla strip order is top-left, bottom-left, top-right, bottom-right; a quad needs TL, BL, BR, TR.
		assertThat(vertex(glyph, 0)).containsExactly(new float[] {10f, 20f, 8 / 128f, 32 / 128f}, within(EPS));
		assertThat(vertex(glyph, 1)).containsExactly(new float[] {10f, 20f + 7.99f, 8 / 128f, (32 + 7.99f) / 128f}, within(EPS));
		assertThat(vertex(glyph, 2)).containsExactly(new float[] {10f + right, 20f + 7.99f, (8 + right) / 128f, (32 + 7.99f) / 128f}, within(EPS));
		assertThat(vertex(glyph, 3)).containsExactly(new float[] {10f + right, 20f, (8 + right) / 128f, 32 / 128f}, within(EPS));
	}

	@Test
	void italicShearsTopRightAndBottomLeft() {
		GlyphQuads.Glyph upright = GlyphQuads.basic(new GlyphQuads.Glyph(), 65, 6, false, 0f, 0f);
		GlyphQuads.Glyph italic = GlyphQuads.basic(new GlyphQuads.Glyph(), 65, 6, true, 0f, 0f);

		assertThat(vertex(italic, 0)[0]).isEqualTo(vertex(upright, 0)[0] + 1f);
		assertThat(vertex(italic, 1)[0]).isEqualTo(vertex(upright, 1)[0] - 1f);
	}

	@Test
	void unicodeGlyphUsesPackedStartAndEndColumns() {
		// glyph_sizes.bin packs the first column in the high nibble and the last one in the low nibble.
		byte size = (byte) ((2 << 4) | 9);
		char chr = 0x4E2D; // a CJK character on page 0x4E

		GlyphQuads.Glyph glyph = GlyphQuads.unicode(new GlyphQuads.Glyph(), chr, size, false, 0f, 0f);

		float h = chr % 16 * 16 + 2f;
		float l = (chr & 255) / 16 * 16;
		float m = 10f - 2f - 0.02f;
		assertThat(glyph.advance()).isEqualTo((10f - 2f) / 2f + 1f);
		assertThat(vertex(glyph, 0)).containsExactly(new float[] {0f, 0f, h / 256f, l / 256f}, within(EPS));
		assertThat(vertex(glyph, 2)).containsExactly(new float[] {m / 2f, 7.99f, (h + m) / 256f, (l + 15.98f) / 256f}, within(EPS));
		assertThat(GlyphQuads.unicodePage(chr)).isEqualTo(0x4E);
	}

	@Test
	void emptyUnicodeGlyphDrawsNothing() {
		GlyphQuads.Glyph glyph = GlyphQuads.unicode(new GlyphQuads.Glyph(), 'x', (byte) 0, false, 0f, 0f);

		assertThat(glyph.advance()).isZero();
		assertThat(glyph.isEmpty()).isTrue();
	}
}
