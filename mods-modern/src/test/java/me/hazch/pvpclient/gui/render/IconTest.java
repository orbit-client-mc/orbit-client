package me.hazch.pvpclient.gui.render;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

class IconTest {

	@Test
	void everyIconDrawsSomethingAtEverySizeUsed() {
		for (Icon icon : Icon.values()) {
			for (int size : new int[] {14, 16, 20, 44}) {
				int[] pixels = icon.pixels(size);
				assertThat(pixels).hasSize(size * size);
				assertThat(Arrays.stream(pixels).map(p -> p >>> 24).max().orElse(0))
					.as("%s at %d px", icon, size).isGreaterThan(128);
			}
		}
	}

	@Test
	void leavesTheCornersEmpty() {
		int[] pixels = Icon.ACTIVITY.pixels(24);

		assertThat(pixels[0] >>> 24).isZero();
		assertThat(pixels[pixels.length - 1] >>> 24).isZero();
	}
}
