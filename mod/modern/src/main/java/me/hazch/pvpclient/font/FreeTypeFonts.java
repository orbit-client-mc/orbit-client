package me.hazch.pvpclient.font;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.stream.IntStream;

import com.mojang.blaze3d.font.TrueTypeGlyphProvider;
import net.minecraft.client.gui.font.providers.FreeTypeUtil;
import me.hazch.pvpclient.font.download.Sfnt;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FreeType;

/**
 * Opens a TrueType font with the game's FreeType, sized by its capital H, as the game's own TrueType provider. The
 * same steps as a {@code "ttf"} font definition, minus the resource pack: the bytes come from {@link FontChoice}.
 */
final class FreeTypeFonts {

	private static final String TRUETYPE = "TrueType";
	private static final char CAPITAL = 'H';
	private static final int UNSIGNED_SHORT = 0xFFFF;
	/**
	 * Variable fonts run FreeType's least used code on bytes downloaded from a catalogue; the game draws one fixed
	 * instance anyway, so they are refused.
	 */
	static final String VARIABLE = "Variable fonts are not supported; choose a static one";
	/**
	 * Stay the game's: the space keeps its width, which scoreboards and tab lists pad with, and box drawing and block
	 * elements have to fill their cells to join up.
	 */
	static final String SKIPPED = IntStream.concat(IntStream.of(' '), IntStream.rangeClosed(0x2500, 0x259F))
		.collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString();

	private FreeTypeFonts() {
	}

	/**
	 * A provider of the font's glyphs, every one of them already read; closing it frees the font.
	 *
	 * @param oversample pixels per GUI pixel the glyphs are drawn at
	 * @throws IOException when FreeType cannot read it as a static TrueType font with a capital to size by, or
	 *                     cannot read one of its glyphs
	 */
	static TrueTypeGlyphProvider load(byte[] data, int sizePercent, int oversample) throws IOException {
		TrueTypeGlyphProvider provider = open(data, sizePercent, oversample);
		try {
			// The game reads them all as it finishes loading, where a broken one would fail the whole reload.
			for (int codepoint : provider.getSupportedGlyphs().toIntArray()) {
				provider.getGlyph(codepoint);
			}
		} catch (RuntimeException e) {
			provider.close();
			throw new IOException("A glyph of the font cannot be read", e);
		}
		return provider;
	}

	private static TrueTypeGlyphProvider open(byte[] data, int sizePercent, int oversample) throws IOException {
		if (Sfnt.isVariable(data)) {
			// Checked on the bytes before FreeType parses anything; the face flag below catches what this misses.
			throw new IOException(VARIABLE);
		}
		ByteBuffer memory = MemoryUtil.memAlloc(data.length).put(data).flip();
		FT_Face face = null;
		try {
			synchronized (FreeTypeUtil.LIBRARY_LOCK) {
				face = newFace(memory);
				if (!TRUETYPE.equals(FreeType.FT_Get_Font_Format(face))) {
					throw new IOException("Not a TrueType font: " + FreeType.FT_Get_Font_Format(face));
				}
				if (FreeType.FT_HAS_MULTIPLE_MASTERS(face)) {
					throw new IOException(VARIABLE);
				}
				if (face.num_fixed_sizes() > 0) {
					// The game uploads glyphs as 8-bit grey only; a bitmap strike can come out in another format.
					throw new IOException("The font has embedded bitmaps, which the game cannot draw");
				}
				FreeTypeUtil.assertError(FreeType.FT_Select_Charmap(face, FreeType.FT_ENCODING_UNICODE),
					"Find unicode charmap");
				float size;
				try {
					size = FontSize.emPixels(capShare(face), sizePercent);
				} catch (IllegalArgumentException e) {
					throw new IOException(e.getMessage(), e);
				}
				return new TrueTypeGlyphProvider(memory, face, size, oversample, 0.0F, 0.0F, SKIPPED);
			}
		} catch (IOException | RuntimeException e) {
			synchronized (FreeTypeUtil.LIBRARY_LOCK) {
				if (face != null) {
					FreeType.FT_Done_Face(face);
				}
			}
			MemoryUtil.memFree(memory);
			throw e;
		}
	}

	private static FT_Face newFace(ByteBuffer memory) {
		try (MemoryStack stack = MemoryStack.stackPush()) {
			PointerBuffer face = stack.mallocPointer(1);
			FreeTypeUtil.assertError(FreeType.FT_New_Memory_Face(FreeTypeUtil.getLibrary(), memory, 0L, face),
				"Initializing font face");
			return FT_Face.create(face.get(0));
		}
	}

	/** The height of the capital H over the em, in the font's own units. */
	private static double capShare(FT_Face face) throws IOException {
		int glyph = FreeType.FT_Get_Char_Index(face, CAPITAL);
		int unitsPerEm = face.units_per_EM() & UNSIGNED_SHORT;
		if (glyph == 0 || unitsPerEm == 0) {
			throw new IOException("The font has no capital H to take its size from");
		}
		FreeTypeUtil.assertError(FreeType.FT_Load_Glyph(face, glyph, FreeType.FT_LOAD_NO_SCALE), "Loading H");
		return face.glyph().metrics().horiBearingY() / (double) unitsPerEm;
	}
}
