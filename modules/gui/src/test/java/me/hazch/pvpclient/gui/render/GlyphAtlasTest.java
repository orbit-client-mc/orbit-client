package me.hazch.pvpclient.gui.render;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Font;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class GlyphAtlasTest {

	private static GlyphAtlas atlas;

	@BeforeAll
	static void buildGeist() throws Exception {
		Font geist = UiFonts.load(UiFonts.Face.REGULAR).deriveFont(14.0F);
		assertThat(geist.getFamily()).startsWith("Geist");
		atlas = GlyphAtlas.build(geist);
	}

	@Test
	void hasEveryCharacterTheScreensUse() {
		for (char c : "Módulos Interpolación adaptativa ¿Ñ? «x» 1–2 …".toCharArray()) {
			assertThat(atlas.glyph(c)).as("glyph for '%s'", c).isNotNull();
		}
	}

	@Test
	void measuresTextFromWholePixelAdvances() {
		assertThat(atlas.textWidth("W")).isGreaterThan(atlas.textWidth("i"));
		assertThat(atlas.textWidth("ab")).isEqualTo(atlas.textWidth("a") + atlas.textWidth("b"));
		assertThat(atlas.textWidth("")).isZero();
	}

	@Test
	void keepsEveryGlyphInsideTheImage() {
		for (char c : GlyphAtlas.CHARACTERS.toCharArray()) {
			GlyphAtlas.Glyph glyph = atlas.glyph(c);
			assertThat(glyph.x() + glyph.width()).isLessThanOrEqualTo(atlas.width());
			assertThat(glyph.y() + glyph.height()).isLessThanOrEqualTo(atlas.height());
		}
	}

	@Test
	void drawsLettersAsCoverageOnWhite() {
		GlyphAtlas.Glyph a = atlas.glyph('A');
		int[] pixels = atlas.pixels();
		int maxAlpha = 0;
		for (int y = a.y(); y < a.y() + a.height(); y++) {
			for (int x = a.x(); x < a.x() + a.width(); x++) {
				maxAlpha = Math.max(maxAlpha, pixels[y * atlas.width() + x] >>> 24);
				assertThat(pixels[y * atlas.width() + x] & 0xFFFFFF).isEqualTo(0xFFFFFF);
			}
		}
		assertThat(maxAlpha).isGreaterThan(200);
		assertThat(atlas.capHeight()).isBetween(8, atlas.ascent());
	}

	@Test
	void fallsBackToAQuestionMarkForUnknownCharacters() {
		assertThat(atlas.glyph('中')).isEqualTo(atlas.glyph('?'));
	}
}
