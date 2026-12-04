package me.hazch.pvpclient.performance.texture;

/**
 * Vanilla's mipmap generation ({@code TextureUtil.generateMipmaps}) with the same pixels, without its ~20 {@code Math.pow}
 * calls per reduced pixel: with a 256x pack that was close to half of a resource reload.
 *
 * <p>Vanilla blends four pixels per channel in linear light: each byte goes through {@code (float) pow(c / 255F, 2.2)}, the
 * four are summed (or averaged) in float, and the result goes back through {@code pow(x, 1 / 2.2) * 255} truncated to an
 * int. The first step has 256 inputs, so it is a table. The last one is a non-decreasing function of a float ({@code pow}
 * is semi-monotonic, the casts and the truncation keep the order) with 256 possible outputs, so it is fully described by
 * the smallest float giving each output, found once by bisection over the float bit patterns. A lookup starts from the
 * output at the bottom of the input's bucket (its float bits without the low mantissa bits, 1/1024 of its value wide, where
 * the curve rises less than one output) and steps up past at most one threshold. Sums and averages are computed in
 * vanilla's order, so every pixel is exactly vanilla's.
 */
public final class Mipmaps {

	private static final double GAMMA = 2.2;
	private static final double INVERSE_GAMMA = 0.45454545454545453;
	private static final float MAX_BYTE = 255.0F;
	private static final int LEVELS = 256;
	private static final int BYTE_MASK = 0xFF;
	private static final int ALPHA_SHIFT = 24;
	/** Below this blended alpha a pixel of a texture with holes becomes fully transparent, as in vanilla. */
	private static final int TRANSPARENT_CUTOFF = 96;
	private static final float FOUR_SAMPLES = 4.0F;
	/** Low float bits dropped for a bucket: 23 mantissa bits minus 10 kept. */
	private static final int BUCKET_SHIFT = 13;

	/** {@code (float) pow(c / 255F, 2.2)} for every byte. */
	private static final float[] LINEAR = new float[LEVELS];
	/** Smallest float sum of four linear values whose opaque blend is each byte. */
	private static final float[] SUM_STEPS;
	/** Smallest float average of the opaque samples whose blend is each byte, for textures with holes. */
	private static final float[] AVERAGE_STEPS;
	/** Output at the bottom of each bucket of {@link #SUM_STEPS}' and {@link #AVERAGE_STEPS}' inputs. */
	private static final byte[] SUM_BUCKETS;
	private static final byte[] AVERAGE_BUCKETS;

	static {
		for (int c = 0; c < LEVELS; c++) {
			LINEAR[c] = (float) Math.pow(c / MAX_BYTE, GAMMA);
		}
		SUM_STEPS = steps(Mipmaps::vanillaFromSum, FOUR_SAMPLES);
		AVERAGE_STEPS = steps(Mipmaps::vanillaFromAverage, 1.0F);
		SUM_BUCKETS = buckets(SUM_STEPS, FOUR_SAMPLES);
		AVERAGE_BUCKETS = buckets(AVERAGE_STEPS, 1.0F);
	}

	private Mipmaps() {
	}

	/** Same contract and result as vanilla's {@code TextureUtil.generateMipmaps(int, int, int[][])}. */
	public static int[][] generate(int mipmaps, int width, int[][] pixels) {
		int[][] levels = new int[mipmaps + 1][];
		levels[0] = pixels[0];
		if (mipmaps <= 0) {
			return levels;
		}
		boolean holes = hasTransparentPixel(pixels[0], pixels.length);
		for (int level = 1; level <= mipmaps; level++) {
			if (pixels[level] != null) {
				levels[level] = pixels[level];
				continue;
			}
			int[] above = levels[level - 1];
			int[] reduced = new int[above.length >> 2];
			int columns = width >> level;
			int rows = reduced.length / columns;
			int aboveRow = columns << 1;
			for (int column = 0; column < columns; column++) {
				for (int row = 0; row < rows; row++) {
					int at = 2 * (column + row * aboveRow);
					reduced[column + row * columns] = blend(above[at], above[at + 1], above[at + aboveRow],
						above[at + 1 + aboveRow], holes);
				}
			}
			levels[level] = reduced;
		}
		return levels;
	}

	/** Vanilla only looks at the first {@code pixels.length} pixels (the number of levels), a quirk kept here. */
	private static boolean hasTransparentPixel(int[] base, int count) {
		for (int i = 0; i < count; i++) {
			if (base[i] >> ALPHA_SHIFT == 0) {
				return true;
			}
		}
		return false;
	}

	static int blend(int a, int b, int c, int d, boolean holes) {
		if (!holes) {
			return blendOpaque(a, b, c, d, 24) << 24 | blendOpaque(a, b, c, d, 16) << 16 | blendOpaque(a, b, c, d, 8) << 8
				| blendOpaque(a, b, c, d, 0);
		}
		float alpha = opaqueSum(a, b, c, d, 24);
		float red = opaqueSum(a, b, c, d, 16);
		float green = opaqueSum(a, b, c, d, 8);
		float blue = opaqueSum(a, b, c, d, 0);
		int outAlpha = average(alpha);
		if (outAlpha < TRANSPARENT_CUTOFF) {
			outAlpha = 0;
		}
		return outAlpha << 24 | average(red) << 16 | average(green) << 8 | average(blue);
	}

	private static int average(float sum) {
		return level(AVERAGE_STEPS, AVERAGE_BUCKETS, sum / FOUR_SAMPLES);
	}

	/** One channel's sum over the samples that are not fully transparent, in vanilla's order. */
	private static float opaqueSum(int a, int b, int c, int d, int shift) {
		float sum = 0.0F;
		if (a >> ALPHA_SHIFT != 0) {
			sum += LINEAR[a >> shift & BYTE_MASK];
		}
		if (b >> ALPHA_SHIFT != 0) {
			sum += LINEAR[b >> shift & BYTE_MASK];
		}
		if (c >> ALPHA_SHIFT != 0) {
			sum += LINEAR[c >> shift & BYTE_MASK];
		}
		if (d >> ALPHA_SHIFT != 0) {
			sum += LINEAR[d >> shift & BYTE_MASK];
		}
		return sum;
	}

	private static int blendOpaque(int a, int b, int c, int d, int shift) {
		float sum = LINEAR[a >> shift & BYTE_MASK] + LINEAR[b >> shift & BYTE_MASK] + LINEAR[c >> shift & BYTE_MASK]
			+ LINEAR[d >> shift & BYTE_MASK];
		return level(SUM_STEPS, SUM_BUCKETS, sum);
	}

	/** The output byte for {@code x}, a non-negative float within the range the buckets were built for. */
	private static int level(float[] steps, byte[] buckets, float x) {
		int out = buckets[Float.floatToRawIntBits(x) >>> BUCKET_SHIFT] & BYTE_MASK;
		while (out < LEVELS - 1 && x >= steps[out + 1]) {
			out++;
		}
		return out;
	}

	/** By binary search over the steps: how many of them (from 1 up) {@code x} reaches. */
	static int searchLevel(float[] steps, float x) {
		int low = 0;
		int high = LEVELS - 1;
		while (low < high) {
			int mid = (low + high + 1) >>> 1;
			if (x >= steps[mid]) {
				low = mid;
			} else {
				high = mid - 1;
			}
		}
		return low;
	}

	/** The output at the lowest float of every bucket from 0 to {@code max}. */
	static byte[] buckets(float[] steps, float max) {
		byte[] buckets = new byte[(Float.floatToRawIntBits(max) >>> BUCKET_SHIFT) + 1];
		for (int bucket = 0; bucket < buckets.length; bucket++) {
			buckets[bucket] = (byte) searchLevel(steps, Float.intBitsToFloat(bucket << BUCKET_SHIFT));
		}
		return buckets;
	}

	/** Vanilla's opaque blend of one channel, from the float sum of the four linear values. */
	static int vanillaFromSum(float sum) {
		float linear = (float) Math.pow(sum * 0.25, INVERSE_GAMMA);
		return (int) (linear * 255.0);
	}

	/** Vanilla's blend of one channel of a texture with holes, from the float average of the opaque samples. */
	static int vanillaFromAverage(float average) {
		return (int) (Math.pow(average, INVERSE_GAMMA) * 255.0);
	}

	@FunctionalInterface
	interface Curve {
		int apply(float x);
	}

	/** For each output byte, the smallest non-negative float up to {@code max} that reaches it (infinity if none does). */
	static float[] steps(Curve curve, float max) {
		float[] steps = new float[LEVELS];
		int maxBits = Float.floatToRawIntBits(max);
		for (int out = 1; out < LEVELS; out++) {
			if (curve.apply(max) < out) {
				steps[out] = Float.POSITIVE_INFINITY;
				continue;
			}
			int low = 0;
			int high = maxBits;
			while (low < high) {
				int mid = (low + high) >>> 1;
				if (curve.apply(Float.intBitsToFloat(mid)) >= out) {
					high = mid;
				} else {
					low = mid + 1;
				}
			}
			steps[out] = Float.intBitsToFloat(low);
		}
		return steps;
	}
}
