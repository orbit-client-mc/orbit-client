package me.hazch.pvpclient.brand;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class SplashLayoutTest {

	@Test
	void scalesWithTheWindowLikeMinecraftsGuiScale() {
		assertThat(SplashLayout.of(854, 480, 263, 60).scale()).isEqualTo(2);
		assertThat(SplashLayout.of(1920, 1080, 263, 60).scale()).isEqualTo(4);
		assertThat(SplashLayout.of(320, 200, 263, 60).scale()).isEqualTo(1);
	}

	@Test
	void centresTheMarkAndWordmarkAsOneBlock() {
		SplashLayout layout = SplashLayout.of(1920, 1080, 263, 60);

		double blockTop = layout.markCentreY() - layout.markSize() / 2;
		double blockBottom = layout.wordmarkY() + layout.wordmarkHeight();
		assertThat(layout.markCentreX()).isEqualTo(960);
		assertThat((blockTop + blockBottom) / 2).isCloseTo(540, within(1.0));
		assertThat(layout.wordmarkX() + layout.wordmarkWidth() / 2).isCloseTo(960, within(0.5));
		assertThat(layout.wordmarkY()).isGreaterThan(layout.markCentreY() + layout.markSize() / 2);
	}

	@Test
	void drawsTheWordmarkAtItsNativeSizeOnAScaleFourScreen() {
		SplashLayout layout = SplashLayout.of(1920, 1080, 263, 60);

		assertThat(layout.wordmarkWidth()).isEqualTo(263);
		assertThat(layout.wordmarkHeight()).isEqualTo(60);
	}

	@Test
	void turnsOnceEveryPeriodAndWrapsAround() {
		assertThat(SplashLayout.angle(0)).isZero();
		assertThat(SplashLayout.angle(SplashLayout.PERIOD_NANOS / 4)).isCloseTo(90, within(1e-6));
		assertThat(SplashLayout.angle(SplashLayout.PERIOD_NANOS * 3 + SplashLayout.PERIOD_NANOS / 2))
			.isCloseTo(180, within(1e-6));
	}

	@Test
	void fadesInOverAQuarterSecond() {
		assertThat(SplashLayout.alpha(0)).isZero();
		assertThat(SplashLayout.alpha(SplashLayout.FADE_NANOS / 2)).isCloseTo(0.5F, within(1e-6F));
		assertThat(SplashLayout.alpha(SplashLayout.FADE_NANOS * 10)).isEqualTo(1F);
	}
}
