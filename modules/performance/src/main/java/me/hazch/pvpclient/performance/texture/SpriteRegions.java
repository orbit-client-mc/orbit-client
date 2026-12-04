package me.hazch.pvpclient.performance.texture;

import java.util.Arrays;
import java.util.List;

/**
 * Which atlas regions a model's quads sample. 1.8.9's baked quads keep no reference to their sprite, only texture
 * coordinates inside the atlas, so a quad belongs to the region that holds the centre of its four coordinates.
 */
public final class SpriteRegions {

	/** A baked quad: four vertices of seven ints, texture u and v at 4 and 5 as float bits. */
	private static final int VERTEX_INTS = 7;
	private static final int U = 4;
	private static final int V = 5;
	private static final int VERTICES = 4;
	private static final int[] NONE = new int[0];

	private SpriteRegions() {
	}

	/**
	 * @param regions {@code uMin, uMax, vMin, vMax} per region, back to back
	 * @param quads   baked vertex data of each quad
	 * @return the distinct indices of the regions some quad samples, in ascending order
	 */
	public static int[] sampled(float[] regions, List<int[]> quads) {
		if (regions.length == 0 || quads.isEmpty()) {
			return NONE;
		}
		int count = regions.length / 4;
		boolean[] hit = new boolean[count];
		int hits = 0;
		for (int[] quad : quads) {
			if (quad.length < VERTEX_INTS * VERTICES) {
				continue;
			}
			float u = 0.0F;
			float v = 0.0F;
			for (int i = 0; i < VERTICES; i++) {
				u += Float.intBitsToFloat(quad[i * VERTEX_INTS + U]);
				v += Float.intBitsToFloat(quad[i * VERTEX_INTS + V]);
			}
			u /= VERTICES;
			v /= VERTICES;
			for (int r = 0; r < count; r++) {
				if (!hit[r] && contains(regions, r, u, v)) {
					hit[r] = true;
					hits++;
				}
			}
			if (hits == count) {
				break;
			}
		}
		int[] out = new int[hits];
		int at = 0;
		for (int r = 0; r < count; r++) {
			if (hit[r]) {
				out[at++] = r;
			}
		}
		return hits == 0 ? NONE : Arrays.copyOf(out, at);
	}

	private static boolean contains(float[] regions, int region, float u, float v) {
		int at = region * 4;
		return u >= regions[at] && u <= regions[at + 1] && v >= regions[at + 2] && v <= regions[at + 3];
	}
}
