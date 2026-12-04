package me.hazch.pvpclient.gui.render;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ThemeTest {

	@Test
	void mixesEveryChannelIncludingAlpha() {
		assertThat(Theme.mix(0x00000000, 0xFFFFFFFF, 0.0F)).isEqualTo(0x00000000);
		assertThat(Theme.mix(0x00000000, 0xFFFFFFFF, 1.0F)).isEqualTo(0xFFFFFFFF);
		assertThat(Theme.mix(0xFF000000, 0xFF0000FF, 0.5F)).isEqualTo(0xFF000080);
	}

	@Test
	void clampsTheBlendFactor() {
		assertThat(Theme.mix(0xFF101010, 0xFF202020, 2.0F)).isEqualTo(0xFF202020);
		assertThat(Theme.mix(0xFF101010, 0xFF202020, -1.0F)).isEqualTo(0xFF101010);
	}
}
