package me.hazch.pvpclient.font;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;

/**
 * Draws a font into a page laid out like the game's {@code ascii.png}: 16 by 16 square cells of 8 units, the baseline
 * 7 units down, each glyph against the left edge of its cell. The game measures the widths from the pixels and draws
 * the page as it draws a high resolution resource pack, so nothing else has to change. No game or GL here.
 *
 * <p>The cell leaves one unit above the capitals and one below the baseline. What reaches further (accents on
 * capitals, the tails of g or y) is flattened into that room, so the rest of the letter keeps its shape.
 */
final class FontPage {

	private static final int CELLS = 16;
	private static final int UNITS = 8;
	private static final int BASELINE_UNITS = 7;
	private static final int CAP_UNITS = 6;
	private static final int PERCENT = 100;
	private static final float REFERENCE_SIZE = 100.0F;
	/**
	 * A capital H shorter than this share of the font size is no capital to size by: real fonts have about 0.7, and a
	 * font squashed flat can still measure a hinted pixel or two on some systems.
	 */
	private static final double SMALLEST_CAP_SHARE = 0.1D;
	private static final String DIGITS = "0123456789";
	/**
	 * The game advances in whole units. A glyph this little past one is narrowed to it, which keeps the gaps between
	 * letters even; further past it, it keeps its width and takes the next.
	 */
	private static final double NARROWED_UNITS = 0.35D;
	/** Narrower glyphs are single strokes, which would turn out thinner than the rest. */
	private static final int FEWEST_NARROWED_UNITS = 2;
	/** Fainter pixels are dropped: the game widens a glyph for any pixel that is not empty. */
	private static final int FAINTEST_ALPHA = 40;
	/** Counts for the width and is never seen: it keeps the game from rounding a glyph's width down and cutting it. */
	private static final int WIDTH_MARK = 0x01FFFFFF;
	private static final int WHITE = 0x00FFFFFF;
	private static final int ALPHA_MASK = 0xFF000000;
	private static final int ALPHA_SHIFT = 24;
	/** Box drawing and block elements, which have to fill their cells to join up. */
	private static final char FIRST_DRAWING = '─';
	private static final char LAST_DRAWING = '▟';
	/** Far enough from the origin to cover any glyph. */
	private static final double REACH = 10_000.0D;

	private FontPage() {
	}

	/**
	 * A new page: {@code base} stretched to the new size, with every character the font has drawn over its cell.
	 *
	 * @param cell        pixels per cell side, a multiple of 8
	 * @param sizePercent height of the capitals, in percent of 6 units
	 * @param smooth      antialiased edges; otherwise every pixel is solid or empty
	 */
	static BufferedImage render(BufferedImage base, Font font, int cell, int sizePercent, boolean smooth) {
		int size = CELLS * cell;
		BufferedImage page = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = page.createGraphics();
		try {
			graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
				RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
			graphics.drawImage(base, 0, 0, size, size, null);
		} finally {
			graphics.dispose();
		}
		FontRenderContext context = new FontRenderContext(null, smooth, true);
		int pixelsPerUnit = cell / UNITS;
		long capPixels = Math.round(CAP_UNITS * pixelsPerUnit * sizePercent / (double) PERCENT);
		Font reference = font.deriveFont(REFERENCE_SIZE);
		double capAtReference = reference.createGlyphVector(context, "H").getVisualBounds().getHeight();
		if (capAtReference < REFERENCE_SIZE * SMALLEST_CAP_SHARE) {
			throw new IllegalArgumentException("The font has no capital H to take its size from: " + font.getFontName());
		}
		Font sized = font.deriveFont((float) (REFERENCE_SIZE * capPixels / capAtReference));
		for (int index = 0; index < VanillaCharset.CHARACTERS.length(); index++) {
			char c = VanillaCharset.CHARACTERS.charAt(index);
			if (!isReplaced(sized, c)) {
				continue;
			}
			int[] pixels = glyph(sized, context, c, cell, capPixels, smooth);
			if (pixels != null) {
				page.setRGB(index % CELLS * cell, index / CELLS * cell, cell, cell, pixels, 0, cell);
			}
		}
		if (DIGITS.chars().allMatch(c -> isReplaced(sized, (char) c))) {
			evenDigits(page, cell);
		}
		return page;
	}

	/**
	 * How far back, in units, to move the second strike of a bold {@code c}. The game strikes one unit apart, further
	 * than these strokes are wide; this leaves about half a unit, in whole pixels of the page.
	 */
	static float boldPullBack(char c, int pixelsPerUnit) {
		return VanillaCharset.CHARACTERS.indexOf(c) < 0 ? 0.0F
			: 1.0F - pixelsPerUnit / 2 / (float) pixelsPerUnit;
	}

	/**
	 * Gives every digit the width of the widest, each one centred in it: with the game's widths taken from the ink, a
	 * counter on screen would otherwise change length as it counts.
	 */
	private static void evenDigits(BufferedImage page, int cell) {
		int widest = DIGITS.chars().map(c -> inkEnd(cellOf(page, (char) c, cell), cell)).max().orElse(0);
		for (char digit : DIGITS.toCharArray()) {
			int[] pixels = cellOf(page, digit, cell);
			int shift = (widest - inkEnd(pixels, cell)) / 2;
			int[] centred = new int[pixels.length];
			for (int y = 0; y < cell; y++) {
				System.arraycopy(pixels, y * cell, centred, y * cell + shift, cell - shift);
			}
			if (widest > 0 && centred[widest - 1] == 0) {
				centred[widest - 1] = WIDTH_MARK;
			}
			int index = VanillaCharset.CHARACTERS.indexOf(digit);
			page.setRGB(index % CELLS * cell, index / CELLS * cell, cell, cell, centred, 0, cell);
		}
	}

	private static int[] cellOf(BufferedImage page, char c, int cell) {
		int index = VanillaCharset.CHARACTERS.indexOf(c);
		return page.getRGB(index % CELLS * cell, index / CELLS * cell, cell, cell, null, 0, cell);
	}

	/** The column after the last one the game would count, the width mark included. */
	private static int inkEnd(int[] pixels, int cell) {
		int end = 0;
		for (int i = 0; i < pixels.length; i++) {
			if (pixels[i] >>> ALPHA_SHIFT != 0) {
				end = Math.max(end, i % cell + 1);
			}
		}
		return end;
	}

	private static boolean isReplaced(Font font, char c) {
		return c != '\0' && c != ' ' && (c < FIRST_DRAWING || c > LAST_DRAWING) && font.canDisplay(c);
	}

	/** The cell's pixels, or null when nothing of the glyph would be seen. */
	private static int[] glyph(Font font, FontRenderContext context, char c, int cell, long capPixels,
			boolean smooth) {
		Shape outline = font.createGlyphVector(context, String.valueOf(c)).getOutline();
		Rectangle2D bounds = outline.getBounds2D();
		if (bounds.isEmpty()) {
			return null;
		}
		int baseline = BASELINE_UNITS * (cell / UNITS);
		// Above this line the glyph may be flattened; at least one unit stays free for accents, however big the font.
		long line = Math.min(capPixels, baseline - cell / UNITS);
		Area fitted = fitVertically(new Area(outline), bounds, baseline, cell - baseline, line);
		double squeeze = squeeze(bounds.getWidth(), cell);
		AffineTransform place = AffineTransform.getTranslateInstance(0, baseline);
		place.scale(squeeze, 1.0D);
		place.translate(-bounds.getX(), 0);

		BufferedImage image = new BufferedImage(cell, cell, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = image.createGraphics();
		try {
			graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
				smooth ? RenderingHints.VALUE_ANTIALIAS_ON : RenderingHints.VALUE_ANTIALIAS_OFF);
			graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
			graphics.setColor(Color.WHITE);
			graphics.fill(place.createTransformedShape(fitted));
		} finally {
			graphics.dispose();
		}
		return finish(image, cell);
	}

	/** How much to narrow a glyph of this width in pixels; 1 to leave it. */
	private static double squeeze(double width, int cell) {
		int pixelsPerUnit = cell / UNITS;
		int units = (int) Math.ceil(width / pixelsPerUnit - NARROWED_UNITS);
		double room = units >= FEWEST_NARROWED_UNITS ? Math.min(units * pixelsPerUnit, cell) : cell;
		return Math.min(1.0D, room / width);
	}

	/**
	 * The outline (baseline at 0, up is negative) with the parts above {@code line} (a height over the baseline) and
	 * below the baseline flattened when they would leave the cell.
	 */
	private static Area fitVertically(Area outline, Rectangle2D bounds, int above, int below, long line) {
		double overshoot = -bounds.getMinY() - line;
		double depth = bounds.getMaxY();
		double room = above - line;
		if (overshoot <= room && depth <= below) {
			return outline;
		}
		Area result = band(outline, -line, 0);
		Area top = band(outline, -REACH, -line);
		if (overshoot > room) {
			top.transform(scaleAbout(-line, room / overshoot));
		}
		Area tail = band(outline, 0, REACH);
		if (depth > below) {
			tail.transform(scaleAbout(0, below / depth));
		}
		result.add(top);
		result.add(tail);
		return result;
	}

	private static Area band(Area outline, double top, double bottom) {
		Area band = new Area(new Rectangle2D.Double(-REACH, top, 2 * REACH, bottom - top));
		band.intersect(outline);
		return band;
	}

	private static AffineTransform scaleAbout(double y, double factor) {
		AffineTransform transform = AffineTransform.getTranslateInstance(0, y);
		transform.scale(1.0D, factor);
		transform.translate(0, -y);
		return transform;
	}

	/** White pixels with the coverage as alpha, without the faintest ones, plus the width mark. */
	private static int[] finish(BufferedImage image, int cell) {
		int[] pixels = image.getRGB(0, 0, cell, cell, null, 0, cell);
		Rectangle ink = null;
		for (int i = 0; i < pixels.length; i++) {
			if (pixels[i] >>> ALPHA_SHIFT < FAINTEST_ALPHA) {
				pixels[i] = 0;
				continue;
			}
			pixels[i] = (pixels[i] & ALPHA_MASK) | WHITE;
			Rectangle dot = new Rectangle(i % cell, i / cell, 1, 1);
			ink = ink == null ? dot : ink.union(dot);
		}
		if (ink == null) {
			return null;
		}
		int pixelsPerUnit = cell / UNITS;
		int end = (ink.x + ink.width + pixelsPerUnit - 1) / pixelsPerUnit * pixelsPerUnit;
		// In the top row, where the column is empty: past the ink, or already part of it.
		if (end > ink.x + ink.width) {
			pixels[end - 1] = WIDTH_MARK;
		}
		return pixels;
	}
}
