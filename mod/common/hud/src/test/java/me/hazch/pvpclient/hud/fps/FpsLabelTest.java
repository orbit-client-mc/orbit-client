package me.hazch.pvpclient.hud.fps;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class FpsLabelTest {

	@Test
	void showsTheFramesPerSecond() {
		FpsLabel label = new FpsLabel();

		assertThat(label.text(98)).isEqualTo("98 FPS");
	}

	@Test
	void reusesTheSameStringWhileFpsIsUnchanged() {
		FpsLabel label = new FpsLabel();

		String first = label.text(144);

		assertThat(label.text(144)).isSameAs(first);
	}

	@Test
	void updatesWhenFpsChanges() {
		FpsLabel label = new FpsLabel();
		label.text(60);

		assertThat(label.text(61)).isEqualTo("61 FPS");
	}

	@Test
	void neverShowsNegativeValues() {
		FpsLabel label = new FpsLabel();

		assertThat(label.text(-1)).isEqualTo("0 FPS");
	}

	@Test
	void formatsChangeTheText() {
		FpsLabel label = new FpsLabel();

		assertThat(label.text(144, FpsLabel.Format.PREFIX)).isEqualTo("FPS: 144");
		assertThat(label.text(144, FpsLabel.Format.NUMBER)).isEqualTo("144");
		assertThat(label.text(144, FpsLabel.Format.SUFFIX)).isEqualTo("144 FPS");
	}
}
