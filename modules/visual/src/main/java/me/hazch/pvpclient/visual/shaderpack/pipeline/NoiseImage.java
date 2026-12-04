package me.hazch.pvpclient.visual.shaderpack.pipeline;

import java.util.Random;

/**
 * The picture of the {@code noisetex} sampler: a square of random bytes in all four channels, the same every run so a pack looks
 * the same every time it is loaded. Packs sample it with wrapping and interpolation to get smooth noise for clouds and water.
 */
public final class NoiseImage {

	public static final int MIN_RESOLUTION = 1;
	/** Larger than any pack asks for; the size comes from the pack's text, so it is bounded. */
	public static final int MAX_RESOLUTION = 1024;
	private static final int CHANNELS = 4;
	private static final long SEED = 0x4E6F697365L;

	private NoiseImage() {
	}

	/** The resolution to make: what the pack asked for, kept inside what this renderer allows. */
	public static int clampResolution(int requested) {
		return Math.max(MIN_RESOLUTION, Math.min(MAX_RESOLUTION, requested));
	}

	/** {@code resolution} by {@code resolution} pixels of RGBA bytes, row by row. */
	public static byte[] bytes(int resolution) {
		int size = clampResolution(resolution);
		byte[] pixels = new byte[size * size * CHANNELS];
		new Random(SEED).nextBytes(pixels);
		return pixels;
	}
}
