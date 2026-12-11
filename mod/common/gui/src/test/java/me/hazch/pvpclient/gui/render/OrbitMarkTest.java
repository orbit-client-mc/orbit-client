package me.hazch.pvpclient.gui.render;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class OrbitMarkTest {

	private static int alpha(int[] pixels, int size, double x, double y) {
		return pixels[(int) (y * size) * size + (int) (x * size)] >>> 24;
	}

	@Test
	void drawsTheRingAroundAnEmptyCentre() {
		int size = 64;
		int[] ring = OrbitMark.RING.pixels(size);

		assertThat(alpha(ring, size, 0.5, 0.5)).as("centre").isZero();
		assertThat(alpha(ring, size, 0.07, 0.5)).as("left edge of the ring").isGreaterThan(200);
		assertThat(alpha(ring, size, 0.5, 0.93)).as("bottom of the ring").isGreaterThan(200);
	}

	@Test
	void cutsTheRingWhereTheMoonSitsAndDrawsTheMoonThere() {
		int size = 64;
		int[] ring = OrbitMark.RING.pixels(size);
		int[] moon = OrbitMark.MOON.pixels(size);
		// Moon centre: 45° up-right on the ring's centre line.
		double moonX = 0.5 + 0.5 * 88 / 102 * Math.cos(Math.toRadians(45));
		double moonY = 0.5 - 0.5 * 88 / 102 * Math.sin(Math.toRadians(45));

		assertThat(alpha(moon, size, moonX, moonY)).isGreaterThan(200);
		assertThat(alpha(ring, size, moonX, moonY)).isZero();
		assertThat(alpha(moon, size, 0.07, 0.5)).as("no moon on the left").isZero();
	}

	@Test
	void drawsBothPartsAtTheSizesTheHeaderUses() {
		for (OrbitMark part : OrbitMark.values()) {
			for (int size : new int[] {16, 22, 28, 44}) {
				int[] pixels = part.pixels(size);

				assertThat(pixels).hasSize(size * size);
				assertThat(java.util.Arrays.stream(pixels).map(p -> p >>> 24).max().orElse(0))
					.as("%s at %d px", part, size).isGreaterThan(128);
			}
		}
	}
}
