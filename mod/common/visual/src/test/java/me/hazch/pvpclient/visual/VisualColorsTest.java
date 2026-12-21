package me.hazch.pvpclient.visual;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class VisualColorsTest {

	@Test
	void fullOpacityIsAnOpaqueColour() {
		assertThat(VisualColors.argb(0x14C8FF, 100)).isEqualTo(0xFF14C8FF);
	}

	@Test
	void halfOpacityIsHalfTheAlpha() {
		assertThat(VisualColors.argb(0xFFFFFF, 50) >>> 24).isEqualTo(128);
	}

	@Test
	void ignoresAlphaBitsOfTheColourAndClampsTheOpacity() {
		assertThat(VisualColors.argb(0x7F123456, 0)).isEqualTo(0x00123456);
		assertThat(VisualColors.argb(0x123456, 250)).isEqualTo(0xFF123456);
	}
}
