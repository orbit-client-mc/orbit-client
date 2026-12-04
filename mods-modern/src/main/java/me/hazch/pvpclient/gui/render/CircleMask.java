package me.hazch.pvpclient.gui.render;

/**
 * An anti-aliased filled circle of a given radius as white ARGB pixels (coverage in alpha), {@code 2r} wide. Its
 * quarters are the corners of rounded rectangles and its middle row and column their edges, at one texel per
 * pixel, so corners stay smooth without multisampling.
 */
public final class CircleMask {

	static final int SUBSAMPLES = 4;
	private static final int WHITE = 0x00FFFFFF;

	private CircleMask() {
	}

	public static int[] pixels(int radius) {
		if (radius < 1) {
			throw new IllegalArgumentException("radius must be at least 1: " + radius);
		}
		int size = radius * 2;
		int[] pixels = new int[size * size];
		double radiusSquared = (double) radius * radius;
		int samples = SUBSAMPLES * SUBSAMPLES;
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				int inside = 0;
				for (int sy = 0; sy < SUBSAMPLES; sy++) {
					double dy = y + (sy + 0.5) / SUBSAMPLES - radius;
					for (int sx = 0; sx < SUBSAMPLES; sx++) {
						double dx = x + (sx + 0.5) / SUBSAMPLES - radius;
						if (dx * dx + dy * dy <= radiusSquared) {
							inside++;
						}
					}
				}
				int alpha = Math.round(255.0F * inside / samples);
				pixels[y * size + x] = alpha << 24 | WHITE;
			}
		}
		return pixels;
	}
}
