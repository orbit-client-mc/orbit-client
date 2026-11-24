package me.hazch.pvpclient.network.diag;

import java.util.concurrent.TimeUnit;

/**
 * Estimates network jitter from packet arrival times alone. A 1.8 server sends entity movement once per tick
 * from its entity tracker, so those packets arrive in bursts about 50 ms apart; a burst starts after a quiet
 * gap, and a burst less than half a tick after the previous one belongs to the same tick. Each interval
 * between bursts is compared with the nearest whole number of ticks, and the deviation is smoothed like the
 * RTP interarrival jitter of RFC 3550 (gain 1/16). Server lag spikes count as jitter too, which is what the
 * player feels anyway.
 *
 * <p>One writer (the connection's network thread); {@link #millis()} may be read from any thread.
 */
public final class TickJitter {

	static final long TICK_NANOS = TimeUnit.MILLISECONDS.toNanos(50);
	static final long BURST_GAP_NANOS = TimeUnit.MILLISECONDS.toNanos(10);
	/** Longer silences (a quiet lobby, a world change) say nothing about the connection. */
	static final int MAX_TICKS_BETWEEN_BURSTS = 10;
	private static final double GAIN = 1.0 / 16.0;
	private static final long NONE = Long.MIN_VALUE;

	private long lastPacket = NONE;
	private long lastBurst = NONE;
	private double jitterNanos;
	private volatile double publishedMillis = Double.NaN;

	public void onPacket(long nowNanos) {
		boolean burstStart = lastPacket == NONE || nowNanos - lastPacket > BURST_GAP_NANOS;
		lastPacket = nowNanos;
		if (!burstStart) {
			return;
		}
		if (lastBurst != NONE) {
			long interval = nowNanos - lastBurst;
			if (interval < TICK_NANOS / 2) {
				// A second burst inside the same tick (the server sent more later in that tick).
				return;
			}
			long ticks = Math.round(interval / (double) TICK_NANOS);
			if (ticks <= MAX_TICKS_BETWEEN_BURSTS) {
				double deviation = Math.abs(interval - ticks * TICK_NANOS);
				jitterNanos += (deviation - jitterNanos) * GAIN;
				publishedMillis = jitterNanos / TimeUnit.MILLISECONDS.toNanos(1);
			}
		}
		lastBurst = nowNanos;
	}

	/** Writer thread only. */
	public void reset() {
		lastPacket = NONE;
		lastBurst = NONE;
		jitterNanos = 0;
		publishedMillis = Double.NaN;
	}

	/** Smoothed jitter in milliseconds, or NaN before two bursts have arrived. */
	public double millis() {
		return publishedMillis;
	}
}
