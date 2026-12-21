package me.hazch.pvpclient.network.diag;

import java.util.concurrent.TimeUnit;

/**
 * Server ticks per second from the world-time packets (one per second, carrying the world age in ticks): age
 * advanced divided by time elapsed over the last ten samples. Written by the network thread, read by the render
 * thread; one sample per second makes the lock free in practice.
 */
public final class TickRate {

	static final int SAMPLES = 11;
	static final long MIN_SPAN_NANOS = TimeUnit.SECONDS.toNanos(2);
	private static final double NANOS_PER_SECOND = TimeUnit.SECONDS.toNanos(1);

	private final long[] ages = new long[SAMPLES];
	private final long[] times = new long[SAMPLES];
	private int next;
	private int count;

	public synchronized void sample(long worldAge, long nowNanos) {
		if (count > 0 && worldAge < ages[newest()]) {
			// A new world (or a server that rewound time): earlier samples belong to something else.
			count = 0;
		}
		ages[next] = worldAge;
		times[next] = nowNanos;
		next = (next + 1) % SAMPLES;
		count = Math.min(count + 1, SAMPLES);
	}

	/** Ticks per second, or NaN until the samples span at least two seconds. */
	public synchronized double tps() {
		if (count < 2) {
			return Double.NaN;
		}
		int oldest = (next - count + SAMPLES) % SAMPLES;
		int newest = newest();
		long span = times[newest] - times[oldest];
		if (span < MIN_SPAN_NANOS) {
			return Double.NaN;
		}
		return (ages[newest] - ages[oldest]) / (span / NANOS_PER_SECOND);
	}

	public synchronized void reset() {
		count = 0;
	}

	private int newest() {
		return (next - 1 + SAMPLES) % SAMPLES;
	}
}
