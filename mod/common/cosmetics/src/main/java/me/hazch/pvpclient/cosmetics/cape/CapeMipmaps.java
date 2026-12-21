package me.hazch.pvpclient.cosmetics.cape;

/**
 * The smaller copies of a picture that the graphics card samples from when it is drawn small: without them a cape a
 * few blocks away, far smaller than its picture, shimmers and jags. Each level is half the last one (rounded down,
 * never below one pixel), as graphics cards size them; a pixel of it is the average of the 2 by 2 block it covers.
 */
public final class CapeMipmaps {

	private static final int CHANNELS = 4;
	private static final int BYTE = 0xFF;
	private static final int BLOCK = 4;

	private CapeMipmaps() {
	}

	/** How many levels a picture of this size has, the full size one included. */
	public static int levels(int width, int height) {
		return Integer.numberOfTrailingZeros(Integer.highestOneBit(Math.max(1, Math.max(width, height)))) + 1;
	}

	/** The size of a side at {@code level}. */
	public static int side(int fullSide, int level) {
		return Math.max(1, fullSide >> level);
	}

	/**
	 * The next level of {@code argb}, a picture {@code width} pixels wide and {@code height} high, row by row. A last
	 * row or column left over on an odd side is dropped, as the size of the level asks.
	 */
	public static int[] half(int[] argb, int width, int height) {
		int halfWidth = side(width, 1);
		int halfHeight = side(height, 1);
		int[] result = new int[halfWidth * halfHeight];
		for (int y = 0; y < halfHeight; y++) {
			int top = Math.min(2 * y, height - 1);
			int bottom = Math.min(top + 1, height - 1);
			for (int x = 0; x < halfWidth; x++) {
				int left = Math.min(2 * x, width - 1);
				int right = Math.min(left + 1, width - 1);
				result[y * halfWidth + x] = average(argb[top * width + left], argb[top * width + right],
					argb[bottom * width + left], argb[bottom * width + right]);
			}
		}
		return result;
	}

	private static int average(int a, int b, int c, int d) {
		int result = 0;
		for (int channel = 0; channel < CHANNELS; channel++) {
			int shift = channel * Byte.SIZE;
			int sum = (a >>> shift & BYTE) + (b >>> shift & BYTE) + (c >>> shift & BYTE) + (d >>> shift & BYTE);
			// Rounded to the nearest, so a flat colour stays the same at every level.
			result |= (sum + BLOCK / 2) / BLOCK << shift;
		}
		return result;
	}
}
