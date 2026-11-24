package me.hazch.pvpclient.gui.render;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class UiScaleTest {

	@Test
	void neverDrawsSmallerThanDesignSize() {
		assertThat(UiScale.of(480)).isEqualTo(1.0F);
		assertThat(UiScale.of(720)).isEqualTo(1.0F);
	}

	@Test
	void growsInQuarterSteps() {
		assertThat(UiScale.of(1080)).isEqualTo(1.25F);
		assertThat(UiScale.of(1440)).isEqualTo(1.75F);
		assertThat(UiScale.of(2160)).isEqualTo(2.75F);
	}

	@Test
	void stopsAtTheMaximum() {
		assertThat(UiScale.of(10_000)).isEqualTo(UiScale.MAX);
	}
}
