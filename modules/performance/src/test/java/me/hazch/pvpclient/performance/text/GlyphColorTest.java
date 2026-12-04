package me.hazch.pvpclient.performance.text;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class GlyphColorTest {

	@Test
	void everyByteComesBackFromTheFloatVanillaSetsForIt() {
		// Vanilla sets the colour as byte / 255F; the vertex must carry that same byte so the pixels stay identical.
		for (int value = 0; value <= 255; value++) {
			assertThat(GlyphColor.toByte(value / 255.0F)).as("byte %d", value).isEqualTo(value);
		}
	}

	@Test
	void theShadowOfAColourKeepsItsQuarterBrightness() {
		// Vanilla's shadow colour is (rgb & 0xFCFCFC) >> 2: still a whole byte per channel.
		int shadow = (0xFFAA55 & 0xFCFCFC) >> 2;

		assertThat(GlyphColor.toByte(((shadow >> 16) & 255) / 255.0F)).isEqualTo((shadow >> 16) & 255);
		assertThat(GlyphColor.toByte(((shadow >> 8) & 255) / 255.0F)).isEqualTo((shadow >> 8) & 255);
		assertThat(GlyphColor.toByte((shadow & 255) / 255.0F)).isEqualTo(shadow & 255);
	}

	@Test
	void valuesOutsideTheRangeAreClamped() {
		assertThat(GlyphColor.toByte(-0.5F)).isZero();
		assertThat(GlyphColor.toByte(1.5F)).isEqualTo(255);
	}
}
