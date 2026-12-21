package me.hazch.pvpclient.font;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import com.mojang.blaze3d.font.TrueTypeGlyphProvider;
import org.junit.jupiter.api.Test;

/** The game's FreeType, run without the game: opening and sizing a font needs no window. */
class FreeTypeFontsTest {

	private static final int OVERSAMPLE = 2;
	private static final int TABLE_COUNT = 4;
	private static final int DIRECTORY = 12;
	private static final int DIRECTORY_ENTRY = 16;
	/** A TrueType header with one table entry and nothing behind it. */
	private static final byte[] HEADER_ONLY = {0, 1, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0};

	private static byte[] geist() throws IOException {
		try (InputStream in = FontFace.GEIST.openBundled()) {
			return in.readAllBytes();
		}
	}

	@Test
	void opensABundledFontWithItsLettersButNotTheSpaceOrTheBoxDrawing() throws IOException {
		TrueTypeGlyphProvider provider = FreeTypeFonts.load(geist(), 100, OVERSAMPLE);
		try {
			assertThat(provider.getSupportedGlyphs()).contains((int) 'A', (int) 'ñ');
			assertThat(provider.getGlyph('A')).isNotNull();
			assertThat(provider.getSupportedGlyphs()).doesNotContain((int) ' ', (int) '─');
		} finally {
			provider.close();
		}
	}

	@Test
	void aBiggerSizeGivesWiderLetters() throws IOException {
		TrueTypeGlyphProvider small = FreeTypeFonts.load(geist(), 80, OVERSAMPLE);
		TrueTypeGlyphProvider big = FreeTypeFonts.load(geist(), 115, OVERSAMPLE);
		try {
			assertThat(big.getGlyph('M').info().getAdvance()).isGreaterThan(small.getGlyph('M').info().getAdvance());
		} finally {
			small.close();
			big.close();
		}
	}

	@Test
	void refusesWhatOnlyLooksLikeAFont() {
		assertThatThrownBy(() -> FreeTypeFonts.load(HEADER_ONLY, 100, OVERSAMPLE))
			.isInstanceOfAny(IOException.class, IllegalStateException.class);
	}

	@Test
	void refusesAVariableFontBeforeFreeTypeReadsIt() throws IOException {
		byte[] variable = withTableRenamed(geist(), "meta", "fvar");

		assertThatThrownBy(() -> FreeTypeFonts.load(variable, 100, OVERSAMPLE))
			.isInstanceOf(IOException.class)
			.hasMessage(FreeTypeFonts.VARIABLE);
	}

	/** The font with one entry of its table directory under another tag. */
	private static byte[] withTableRenamed(byte[] font, String from, String to) {
		byte[] renamed = font.clone();
		int tables = (font[TABLE_COUNT] & 0xFF) << 8 | font[TABLE_COUNT + 1] & 0xFF;
		byte[] wanted = from.getBytes(StandardCharsets.US_ASCII);
		for (int i = 0; i < tables; i++) {
			int entry = DIRECTORY + i * DIRECTORY_ENTRY;
			if (Arrays.equals(font, entry, entry + wanted.length, wanted, 0, wanted.length)) {
				System.arraycopy(to.getBytes(StandardCharsets.US_ASCII), 0, renamed, entry, wanted.length);
				return renamed;
			}
		}
		throw new IllegalArgumentException("No table " + from);
	}
}
