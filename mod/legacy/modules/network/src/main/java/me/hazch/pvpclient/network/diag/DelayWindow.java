package me.hazch.pvpclient.network.diag;

import java.util.Arrays;
import java.util.concurrent.TimeUnit;

/** The last {@value #SIZE} delays, for a median and a maximum. One thread only (the render thread). */
public final class DelayWindow {

	static final int SIZE = 256;
	private static final double NANOS_PER_MILLI = TimeUnit.MILLISECONDS.toNanos(1);

	private final long[] delays = new long[SIZE];
	private final long[] sorted = new long[SIZE];
	private int next;
	private int count;

	public void record(long nanos) {
		delays[next] = nanos;
		next = (next + 1) % SIZE;
		count = Math.min(count + 1, SIZE);
	}

	/** Median in milliseconds, or NaN when empty. */
	public double medianMillis() {
		if (count == 0) {
			return Double.NaN;
		}
		System.arraycopy(delays, 0, sorted, 0, count);
		Arrays.sort(sorted, 0, count);
		return sorted[count / 2] / NANOS_PER_MILLI;
	}

	/** Maximum in milliseconds, or NaN when empty. */
	public double maxMillis() {
		if (count == 0) {
			return Double.NaN;
		}
		long max = 0;
		for (int i = 0; i < count; i++) {
			max = Math.max(max, delays[i]);
		}
		return max / NANOS_PER_MILLI;
	}

	public void clear() {
		count = 0;
		next = 0;
	}
}
