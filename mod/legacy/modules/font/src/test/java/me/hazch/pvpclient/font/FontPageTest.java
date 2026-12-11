package me.hazch.pvpclient.font;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.awt.Font;
import java.awt.image.BufferedImage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class FontPageTest {

	/** The vanilla page's size: 16 cells of 8 pixels. */
	private static final int BASE_SIZE = 128;
	private static final int OPAQUE_RED = 0xFFFF0000;
	private static final Font FONT = new Font(Font.SANS_SERIF, Font.PLAIN, 1);

	/** A page whose every pixel can be told apart from rendered text, which is white. */
	private static BufferedImage redBase() {
		BufferedImage base = new BufferedImage(BASE_SIZE, BASE_SIZE, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < BASE_SIZE; y++) {
			for (int x = 0; x < BASE_SIZE; x++) {
				base.setRGB(x, y, OPAQUE_RED);
			}
		}
		return base;
	}

	private static BufferedImage render(int cell, boolean smooth) {
		return FontPage.render(redBase(), FONT, cell, 100, smooth);
	}

	/** The pixel of a character's cell, in cell coordinates. */
	private static int pixel(BufferedImage page, char c, int x, int y) {
		int cell = page.getWidth() / 16;
		int index = VanillaCharset.CHARACTERS.indexOf(c);
		return page.getRGB(index % 16 * cell + x, index / 16 * cell + y);
	}

	/** How the game measures a glyph (see {@code TextRenderer#init}). */
	private static int gameAdvance(BufferedImage page, char c) {
		int cell = page.getWidth() / 16;
		int last = cell - 1;
		while (last >= 0 && isColumnEmpty(page, c, last)) {
			last--;
		}
		return (int) (0.5D + (last + 1) * (8.0F / cell)) + 1;
	}

	private static boolean isColumnEmpty(BufferedImage page, char c, int x) {
		for (int y = 0; y < page.getWidth() / 16; y++) {
			if (pixel(page, c, x, y) >>> 24 != 0) {
				return false;
			}
		}
		return true;
	}

	/** The rightmost column with something to see; -1 for none. */
	private static int lastVisibleColumn(BufferedImage page, char c) {
		int cell = page.getWidth() / 16;
		for (int x = cell - 1; x >= 0; x--) {
			for (int y = 0; y < cell; y++) {
				if (pixel(page, c, x, y) >>> 24 > 1) {
					return x;
				}
			}
		}
		return -1;
	}

	private static int lowestVisibleRow(BufferedImage page, char c) {
		int cell = page.getWidth() / 16;
		for (int y = cell - 1; y >= 0; y--) {
			for (int x = 0; x < cell; x++) {
				if (pixel(page, c, x, y) >>> 24 > 1) {
					return y;
				}
			}
		}
		return -1;
	}

	@ParameterizedTest
	@ValueSource(ints = {16, 24, 32})
	void thePageHasSixteenCellsOfTheAskedSize(int cell) {
		BufferedImage page = render(cell, true);

		assertThat(page.getWidth()).isEqualTo(16 * cell);
		assertThat(page.getHeight()).isEqualTo(16 * cell);
	}

	@Test
	void aLetterReplacesItsCellAndStartsAtTheLeftEdge() {
		BufferedImage page = render(32, true);

		assertThat(lastVisibleColumn(page, 'A')).isPositive();
		assertThat(isColumnEmpty(page, 'A', 0)).isFalse();
		for (int y = 0; y < 32; y++) {
			for (int x = 0; x < 32; x++) {
				assertThat(pixel(page, 'A', x, y)).isNotEqualTo(OPAQUE_RED);
			}
		}
	}

	@ParameterizedTest
	@ValueSource(ints = {16, 24, 32})
	void theWidthTheGameMeasuresNeverCutsAGlyph(int cell) {
		BufferedImage page = render(cell, true);
		int pixelsPerUnit = cell / 8;

		for (char c : "iIl1.,MW@mgfjÁñ%".toCharArray()) {
			// The game draws (advance - 1) units of the cell.
			int drawn = (gameAdvance(page, c) - 1) * pixelsPerUnit;
			assertThat(lastVisibleColumn(page, c)).as("ink of %s", c).isBetween(0, drawn - 1);
		}
	}

	@Test
	void aNarrowLetterAdvancesLessThanAWideOne() {
		BufferedImage page = render(32, true);

		assertThat(gameAdvance(page, 'i')).isLessThan(gameAdvance(page, 'M'));
	}

	@ParameterizedTest
	@ValueSource(ints = {16, 24, 32})
	void allTheDigitsAdvanceTheSameSoThatCountersDoNotMove(int cell) {
		BufferedImage page = render(cell, true);

		assertThat("0123456789".chars().map(c -> gameAdvance(page, (char) c)).distinct().count()).isEqualTo(1);
	}

	@Test
	void lettersSitOnTheVanillaBaselineAndTailsHangBelowIt() {
		BufferedImage page = render(32, true);
		int baseline = 7 * 4;

		assertThat(lowestVisibleRow(page, 'H')).isEqualTo(baseline - 1);
		assertThat(lowestVisibleRow(page, 'g')).isBetween(baseline, 31);
	}

	@Test
	void anAccentedCapitalKeepsItsAccentInTheCell() {
		BufferedImage page = render(32, true);

		// The accent is drawn above the cap line, which is one unit below the top of the cell.
		boolean hasInkAbove = false;
		for (int y = 0; y < 4; y++) {
			for (int x = 0; x < 32; x++) {
				hasInkAbove |= pixel(page, 'Á', x, y) >>> 24 > 1;
			}
		}
		assertThat(hasInkAbove).isTrue();
	}

	@ParameterizedTest
	@ValueSource(ints = {16, 24, 32})
	void atTheBiggestSizeAnAccentedCapitalStillLooksUnlikeThePlainOne(int cell) {
		BufferedImage page = FontPage.render(redBase(), FONT, cell, 115, true);

		assertThat(cellPixels(page, 'Á')).isNotEqualTo(cellPixels(page, 'A'));
		assertThat(cellPixels(page, 'Ñ')).isNotEqualTo(cellPixels(page, 'N'));
	}

	private static int[] cellPixels(BufferedImage page, char c) {
		int cell = page.getWidth() / 16;
		int[] pixels = new int[cell * cell];
		for (int i = 0; i < pixels.length; i++) {
			pixels[i] = pixel(page, c, i % cell, i / cell);
		}
		return pixels;
	}

	@Test
	void aFontWithoutCapitalsIsRefused() {
		Font noOutlines = FONT.deriveFont(java.awt.geom.AffineTransform.getScaleInstance(1.0D, 0.0D));

		assertThatThrownBy(() -> FontPage.render(redBase(), noOutlines, 32, 100, true))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void drawingsTheGameBuildsWithTextKeepTheBasePage() {
		BufferedImage page = render(32, true);

		for (char c : new char[] {'░', '│', '█', '▀'}) {
			assertThat(pixel(page, c, 10, 10)).as("cell of %s", c).isEqualTo(OPAQUE_RED);
		}
		assertThat(pixel(page, ' ', 10, 10)).isEqualTo(OPAQUE_RED);
	}

	@Test
	void withoutSmoothingEveryPixelIsSolidOrEmpty() {
		BufferedImage page = render(16, false);

		for (char c : "ABCabc123".toCharArray()) {
			for (int y = 0; y < 16; y++) {
				for (int x = 0; x < 16; x++) {
					// Alpha 1 is the invisible mark that sets the width.
					assertThat(pixel(page, c, x, y) >>> 24).isIn(0, 1, 255);
				}
			}
		}
	}

	@ParameterizedTest
	@CsvSource({"2, 1", "3, 1", "4, 2", "5, 2", "8, 4"})
	void boldStrikesAboutHalfAUnitApartInWholePixels(int pixelsPerUnit, int pixelsApart) {
		float apart = 1.0F - FontPage.boldPullBack('A', pixelsPerUnit);

		assertThat(apart * pixelsPerUnit).isCloseTo(pixelsApart, within(0.001F));
	}

	@Test
	void charactersThatAreNotOnThePageKeepTheGamesBold() {
		assertThat(FontPage.boldPullBack('漢', 2)).isZero();
	}

	@Test
	void theBasePageIsNotTouched() {
		BufferedImage base = redBase();

		FontPage.render(base, FONT, 32, 100, true);

		assertThat(base.getRGB(10, 70)).isEqualTo(OPAQUE_RED);
	}
}
