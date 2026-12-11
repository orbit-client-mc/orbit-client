package me.hazch.pvpclient.gui.render;

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

/**
 * A sized font rasterised once with Java2D into one white-on-transparent image (coverage in alpha). Hinted with
 * whole-pixel advances, so text drawn at whole pixels is crisp. No GL here; {@code UiFont} uploads it.
 */
public final class GlyphAtlas {

	/** Printable ASCII, Latin-1 and the few typographic marks the screens use. */
	public static final String CHARACTERS = characters();

	static final int ATLAS_WIDTH = 512;
	private static final int PADDING = 1;
	private static final int WHITE = 0x00FFFFFF;

	/** Position in the atlas and placement relative to the pen on the baseline. */
	public record Glyph(int x, int y, int width, int height, int offsetX, int offsetY, int advance) {
	}

	private final int width;
	private final int height;
	private final int[] pixels;
	private final Map<Character, Glyph> glyphs;
	private final int ascent;
	private final int descent;
	private final int capHeight;

	private GlyphAtlas(int width, int height, int[] pixels, Map<Character, Glyph> glyphs, int ascent, int descent) {
		this.width = width;
		this.height = height;
		this.pixels = pixels;
		this.glyphs = Map.copyOf(glyphs);
		this.ascent = ascent;
		this.descent = descent;
		Glyph capital = this.glyphs.get('H');
		this.capHeight = capital == null ? ascent : capital.height();
	}

	public static GlyphAtlas build(Font font) {
		FontRenderContext context = new FontRenderContext(null, true, false);
		Map<Character, GlyphVector> vectors = new HashMap<>();
		Map<Character, Glyph> glyphs = new HashMap<>();
		int penX = PADDING;
		int penY = PADDING;
		int rowHeight = 0;
		for (char c : CHARACTERS.toCharArray()) {
			if (!font.canDisplay(c)) {
				continue;
			}
			GlyphVector vector = font.createGlyphVector(context, String.valueOf(c));
			Rectangle bounds = vector.getPixelBounds(context, 0, 0);
			int advance = Math.round(vector.getGlyphMetrics(0).getAdvance());
			if (penX + bounds.width + PADDING > ATLAS_WIDTH) {
				penX = PADDING;
				penY += rowHeight + PADDING;
				rowHeight = 0;
			}
			glyphs.put(c, new Glyph(penX, penY, bounds.width, bounds.height, bounds.x, bounds.y, advance));
			vectors.put(c, vector);
			penX += bounds.width + PADDING;
			rowHeight = Math.max(rowHeight, bounds.height);
		}
		int height = Integer.highestOneBit(Math.max(1, penY + rowHeight + PADDING) - 1) << 1;

		BufferedImage image = new BufferedImage(ATLAS_WIDTH, height, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = image.createGraphics();
		try {
			graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			graphics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
			graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			graphics.setColor(java.awt.Color.WHITE);
			for (Map.Entry<Character, Glyph> entry : glyphs.entrySet()) {
				Glyph glyph = entry.getValue();
				graphics.drawGlyphVector(vectors.get(entry.getKey()), glyph.x() - glyph.offsetX(), glyph.y() - glyph.offsetY());
			}
		} finally {
			graphics.dispose();
		}
		int[] pixels = image.getRGB(0, 0, ATLAS_WIDTH, height, null, 0, ATLAS_WIDTH);
		for (int i = 0; i < pixels.length; i++) {
			pixels[i] = (pixels[i] & 0xFF000000) | WHITE;
		}
		java.awt.font.LineMetrics metrics = font.getLineMetrics("Hg", context);
		return new GlyphAtlas(ATLAS_WIDTH, height, pixels, glyphs, Math.round(metrics.getAscent()),
			Math.round(metrics.getDescent()));
	}

	/** The glyph for {@code c}, or '?' when the font has none. */
	public Glyph glyph(char c) {
		Glyph glyph = glyphs.get(c);
		return glyph != null ? glyph : glyphs.get('?');
	}

	public int textWidth(String text) {
		int total = 0;
		for (int i = 0; i < text.length(); i++) {
			Glyph glyph = glyph(text.charAt(i));
			if (glyph != null) {
				total += glyph.advance();
			}
		}
		return total;
	}

	public int width() {
		return width;
	}

	public int height() {
		return height;
	}

	/** ARGB, row by row; a copy. */
	public int[] pixels() {
		return pixels.clone();
	}

	public int ascent() {
		return ascent;
	}

	public int descent() {
		return descent;
	}

	/** Height of a capital letter, for centring text in a box. */
	public int capHeight() {
		return capHeight;
	}

	private static String characters() {
		StringBuilder chars = new StringBuilder();
		for (char c = 32; c < 127; c++) {
			chars.append(c);
		}
		for (char c = 160; c <= 255; c++) {
			chars.append(c);
		}
		return chars.append("–—…•←→↑↓“”‘’").toString();
	}
}
