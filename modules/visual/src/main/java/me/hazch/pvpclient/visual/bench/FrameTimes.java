package me.hazch.pvpclient.visual.bench;

import java.util.Arrays;

/**
 * The time of each frame as it is told, one call per frame: the time of a frame is the time since the call before it, so the first
 * call only starts the clock. Frames past {@link #CAPACITY} are not kept.
 */
final class FrameTimes {

	static final int CAPACITY = 1_000_000;
	private static final int INITIAL = 8192;

	private long[] nanos = new long[INITIAL];
	private int count;
	private long last;
	private boolean started;

	/** A frame ended at {@code nowNanos} (any clock that only goes forward, in nanoseconds). */
	void frame(long nowNanos) {
		if (started && count < CAPACITY) {
			if (count == nanos.length) {
				nanos = Arrays.copyOf(nanos, Math.min(CAPACITY, nanos.length * 2));
			}
			nanos[count++] = nowNanos - last;
		}
		started = true;
		last = nowNanos;
	}

	int count() {
		return count;
	}

	/** The statistics of the frames so far, or null when there is none. */
	FrameStats stats() {
		return count == 0 ? null : FrameStats.of(nanos, count);
	}
}
