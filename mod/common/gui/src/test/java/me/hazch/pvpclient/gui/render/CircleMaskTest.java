package me.hazch.pvpclient.gui.render;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

class CircleMaskTest {

	private static int alpha(int[] pixels, int size, int x, int y) {
		return pixels[y * size + x] >>> 24;
	}

	@Test
	void isOpaqueInsideTransparentOutsideAndSoftOnTheEdge() {
		int radius = 8;
		int size = radius * 2;
		int[] pixels = CircleMask.pixels(radius);

		assertThat(pixels).hasSize(size * size);
		assertThat(alpha(pixels, size, radius, radius)).isEqualTo(255);
		assertThat(alpha(pixels, size, 0, 0)).isZero();
		assertThat(alpha(pixels, size, 0, radius)).isEqualTo(255);
		// The circle crosses the diagonal at r - r/√2 ≈ 2.3: that pixel is partly covered.
		assertThat(alpha(pixels, size, 2, 2)).isBetween(1, 254);
	}

	@Test
	void isSymmetricSoQuartersMatchAsCorners() {
		int radius = 6;
		int size = radius * 2;
		int[] pixels = CircleMask.pixels(radius);

		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				assertThat(alpha(pixels, size, x, y)).isEqualTo(alpha(pixels, size, size - 1 - x, y));
				assertThat(alpha(pixels, size, x, y)).isEqualTo(alpha(pixels, size, x, size - 1 - y));
			}
		}
	}

	@Test
	void keepsColourWhiteSoFilteringNeverDarkensEdges() {
		for (int pixel : CircleMask.pixels(4)) {
			assertThat(pixel & 0xFFFFFF).isEqualTo(0xFFFFFF);
		}
	}

	@Test
	void rejectsRadiusBelowOne() {
		assertThatIllegalArgumentException().isThrownBy(() -> CircleMask.pixels(0));
	}
}
