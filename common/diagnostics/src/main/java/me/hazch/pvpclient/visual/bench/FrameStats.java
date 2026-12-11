package me.hazch.pvpclient.visual.bench;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * What a run measured, from the time each frame took.
 *
 * <p>A percentile is the nearest-rank one: the p95 is the time that 95% of the frames did not exceed. The 1% low is the frame
 * rate of the slowest 1% of the frames taken together (at least one frame), which is what a player feels as a stutter.
 * {@code quarterMeansMs} is the mean of each fourth of the run in order: a first one far above the others means the world was
 * still settling and the warm-up was too short.
 */
public record FrameStats(int frames, double seconds, double meanMs, double minMs, double maxMs, double p50Ms, double p95Ms, double p99Ms,
		double meanFps, double lowFps, List<Double> quarterMeansMs) {

	private static final double NANOS_PER_MILLI = 1.0e6;
	private static final double MILLIS_PER_SECOND = 1000.0;
	private static final int QUARTERS = 4;

	public FrameStats {
		quarterMeansMs = List.copyOf(quarterMeansMs);
	}

	/** The first {@code count} entries of {@code nanos}, the time of one frame each. */
	static FrameStats of(long[] nanos, int count) {
		if (count <= 0 || count > nanos.length) {
			throw new IllegalArgumentException("count must be 1.." + nanos.length + ", was " + count);
		}
		long[] sorted = Arrays.copyOf(nanos, count);
		Arrays.sort(sorted);
		long total = 0;
		for (int i = 0; i < count; i++) {
			total += sorted[i];
		}
		double meanMs = total / (double) count / NANOS_PER_MILLI;
		double seconds = total / (NANOS_PER_MILLI * MILLIS_PER_SECOND);
		return new FrameStats(count, seconds, meanMs, sorted[0] / NANOS_PER_MILLI, sorted[count - 1] / NANOS_PER_MILLI,
			percentile(sorted, 50), percentile(sorted, 95), percentile(sorted, 99), MILLIS_PER_SECOND / meanMs,
			slowestShareFps(sorted), quarterMeans(nanos, count));
	}

	private static double percentile(long[] sorted, int percent) {
		int rank = (int) Math.ceil(percent / 100.0 * sorted.length);
		return sorted[Math.max(1, Math.min(sorted.length, rank)) - 1] / NANOS_PER_MILLI;
	}

	private static double slowestShareFps(long[] sorted) {
		int worst = Math.max(1, sorted.length / 100);
		long total = 0;
		for (int i = sorted.length - worst; i < sorted.length; i++) {
			total += sorted[i];
		}
		return MILLIS_PER_SECOND / (total / (double) worst / NANOS_PER_MILLI);
	}

	private static List<Double> quarterMeans(long[] nanos, int count) {
		List<Double> means = new ArrayList<>(QUARTERS);
		for (int quarter = 0; quarter < QUARTERS; quarter++) {
			int from = quarter * count / QUARTERS;
			int to = (quarter + 1) * count / QUARTERS;
			long total = 0;
			for (int i = from; i < to; i++) {
				total += nanos[i];
			}
			means.add(to == from ? 0.0 : total / (double) (to - from) / NANOS_PER_MILLI);
		}
		return means;
	}
}
