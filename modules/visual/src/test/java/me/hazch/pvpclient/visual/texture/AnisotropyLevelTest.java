package me.hazch.pvpclient.visual.texture;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AnisotropyLevelTest {

	@Test
	void levelIsLimitedToWhatTheGpuSupports() {
		assertThat(AnisotropyLevel.clamp(16, 8)).isEqualTo(8.0F);
		assertThat(AnisotropyLevel.clamp(4, 16)).isEqualTo(4.0F);
	}

	@Test
	void neverGoesBelowOff() {
		assertThat(AnisotropyLevel.clamp(4, 0)).isEqualTo(1.0F);
	}

	@Test
	void labelsShowTheSampleCount() {
		assertThat(AnisotropyLevel.X16.label()).isEqualTo("16x");
	}
}
