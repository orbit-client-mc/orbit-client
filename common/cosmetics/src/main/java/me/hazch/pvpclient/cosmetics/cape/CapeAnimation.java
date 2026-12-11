package me.hazch.pvpclient.cosmetics.cape;

import java.util.Arrays;

/** Which frame shows at a given moment. Asked every frame the game draws, so asking creates nothing. */
public final class CapeAnimation {

	/** When each frame ends, counted from the start of a round. */
	private final long[] ends;

	public CapeAnimation(int[] delaysMillis) {
		ends = new long[delaysMillis.length];
		long end = 0;
		for (int i = 0; i < delaysMillis.length; i++) {
			end += delaysMillis[i];
			ends[i] = end;
		}
	}

	public int frameAt(long millis) {
		long round = ends[ends.length - 1];
		if (ends.length == 1 || round <= 0) {
			return 0;
		}
		int found = Arrays.binarySearch(ends, Math.floorMod(millis, round));
		// Found: that frame just ended. Not found: -(index of the first frame still to end) - 1.
		return found >= 0 ? found + 1 : -found - 1;
	}
}
