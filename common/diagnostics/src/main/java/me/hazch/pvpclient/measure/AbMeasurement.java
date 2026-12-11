package me.hazch.pvpclient.measure;

import java.util.Arrays;
import java.util.Random;

/**
 * Frame times with something switched on and off in short stretches. Each pair of neighbouring stretches has one
 * of each, in random order, so a scene that slowly changes weighs on both alike. Its clock only moves with the
 * frames it is given. Storage is reserved up front: taking a sample creates nothing.
 */
public final class AbMeasurement {

	/** A stretch with fewer counted frames than this says nothing, and neither does its pair. */
	private static final int MIN_FRAMES_PER_STRETCH = 20;
	/** Room for this frame rate during the whole measurement; frames beyond it are not stored. */
	private static final long SHORTEST_EXPECTED_FRAME_NANOS = 250_000L;
	private static final double NANOS_PER_MILLI = 1_000_000.0;
	private static final double MEDIAN = 0.5;
	private static final double LOW = 0.25;
	private static final double HIGH = 0.75;
	private static final double SLOWEST = 0.99;

	private final long stretchNanos;
	private final long warmupNanos;
	private final boolean[] isOnByStretch;
	private final long[] times;
	private final int[] stretches;
	private int count;
	private long elapsed;

	/**
	 * @param warmupNanos not counted at the start of each stretch, while caches fill again after a change
	 */
	public AbMeasurement(long durationNanos, long stretchNanos, long warmupNanos, Random order) {
		this.stretchNanos = stretchNanos;
		this.warmupNanos = warmupNanos;
		int pairs = (int) (durationNanos / stretchNanos / 2);
		isOnByStretch = new boolean[2 * pairs];
		for (int pair = 0; pair < pairs; pair++) {
			boolean isOnFirst = order.nextBoolean();
			isOnByStretch[2 * pair] = isOnFirst;
			isOnByStretch[2 * pair + 1] = !isOnFirst;
		}
		int capacity = Math.toIntExact(isOnByStretch.length * stretchNanos / SHORTEST_EXPECTED_FRAME_NANOS);
		times = new long[capacity];
		stretches = new int[capacity];
	}

	/** Whether the next frame belongs to the "on" side. */
	boolean isOn() {
		return isOnByStretch[stretch()];
	}

	boolean isDone() {
		return elapsed >= isOnByStretch.length * stretchNanos;
	}

	void frame(long nanos) {
		if (isDone()) {
			return;
		}
		int stretch = stretch();
		if (elapsed - stretch * stretchNanos >= warmupNanos && count < times.length) {
			times[count] = nanos;
			stretches[count] = stretch;
			count++;
		}
		elapsed += nanos;
	}

	AbReport report() {
		double[] differences = new double[isOnByStretch.length / 2];
		int pairs = 0;
		int faster = 0;
		int slower = 0;
		for (int pair = 0; pair < isOnByStretch.length / 2; pair++) {
			long[] first = framesOf(2 * pair);
			long[] second = framesOf(2 * pair + 1);
			if (first.length < MIN_FRAMES_PER_STRETCH || second.length < MIN_FRAMES_PER_STRETCH) {
				continue;
			}
			boolean isOnFirst = isOnByStretch[2 * pair];
			double difference = millisAt(isOnFirst ? first : second, MEDIAN)
					- millisAt(isOnFirst ? second : first, MEDIAN);
			differences[pairs++] = difference;
			if (difference < 0) {
				faster++;
			} else if (difference > 0) {
				slower++;
			}
		}
		double[] sorted = Arrays.copyOf(differences, pairs);
		Arrays.sort(sorted);
		return new AbReport(pairs, faster, slower, at(sorted, MEDIAN), at(sorted, LOW), at(sorted, HIGH), side(true),
				side(false));
	}

	private int stretch() {
		return (int) Math.min(elapsed / stretchNanos, isOnByStretch.length - 1);
	}

	/** The counted frame times of one stretch, sorted. */
	private long[] framesOf(int stretch) {
		long[] frames = new long[count];
		int found = 0;
		for (int i = 0; i < count; i++) {
			if (stretches[i] == stretch) {
				frames[found++] = times[i];
			}
		}
		long[] sorted = Arrays.copyOf(frames, found);
		Arrays.sort(sorted);
		return sorted;
	}

	private AbReport.Side side(boolean isOn) {
		long[] frames = new long[count];
		int found = 0;
		for (int i = 0; i < count; i++) {
			if (isOnByStretch[stretches[i]] == isOn) {
				frames[found++] = times[i];
			}
		}
		long[] sorted = Arrays.copyOf(frames, found);
		Arrays.sort(sorted);
		return new AbReport.Side(found, millisAt(sorted, MEDIAN), millisAt(sorted, SLOWEST));
	}

	/** The value below which this share of the sorted values falls, in milliseconds; 0 without values. */
	private static double millisAt(long[] sortedNanos, double share) {
		return sortedNanos.length == 0 ? 0 : sortedNanos[index(sortedNanos.length, share)] / NANOS_PER_MILLI;
	}

	private static double at(double[] sorted, double share) {
		return sorted.length == 0 ? 0 : sorted[index(sorted.length, share)];
	}

	private static int index(int length, double share) {
		return Math.max(0, (int) Math.ceil(share * length) - 1);
	}
}
