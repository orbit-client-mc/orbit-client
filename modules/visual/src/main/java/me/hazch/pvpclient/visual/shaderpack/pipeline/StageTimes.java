package me.hazch.pvpclient.visual.shaderpack.pipeline;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Splits the GPU's timeline of frames into labelled stages and averages them over a window. A frame is a list of marks, each a
 * label and the GPU timestamp when it was reached; a stage lasts from its mark to the next one, and the last one to the end of the
 * frame. A label marked more than once in a frame (the world, left for the sky and come back to) adds up.
 *
 * <p>The stages cover the whole frame, including time the GPU waited for the CPU or for the display, which shows up in whichever
 * stage was being drawn then. Not thread safe: the render thread only.
 */
public final class StageTimes {

	/** Distinct labels kept; the labels come from a pack's program names, so there must be a bound on them. */
	public static final int MAX_LABELS = 64;
	/** Where the time of the labels past {@link #MAX_LABELS} goes. */
	public static final String OTHER = "other";

	private static final double NANOS_PER_MILLI = 1_000_000.0;
	private static final double MILLIS_PER_SECOND = 1000.0;
	private static final int PERCENT = 100;

	/**
	 * One stage's average: its label, GPU milliseconds per frame, its share of the GPU's frame (0 to 1), and the milliseconds per
	 * frame the render thread spent between its mark and the next (0 when no CPU times were given).
	 */
	public record Entry(String label, double millis, double share, double cpuMillis) {

		private double longest() {
			return Math.max(millis, cpuMillis);
		}
	}

	private final Map<String, Long> nanosByLabel = new LinkedHashMap<>();
	private final Map<String, Long> cpuNanosByLabel = new LinkedHashMap<>();
	private long totalNanos;
	private int frames;
	private boolean hasCpu;

	/** Adds a frame with GPU times only; see {@link #addFrame(List, long[], long, long[], long)}. */
	public void addFrame(List<String> labels, long[] stamps, long endStamp) {
		addFrame(labels, stamps, endStamp, null, 0L);
	}

	/**
	 * Adds a frame.
	 *
	 * @param labels the stages, in the order they were marked
	 * @param stamps the GPU timestamp (nanoseconds) of each mark
	 * @param endStamp when the frame ended on the GPU's clock, which is when the next one began
	 * @param cpuStamps the render thread's clock at each mark, or null for none; it says where the CPU, not the GPU, spends the frame
	 * @param cpuEndStamp when the frame ended on the render thread's clock
	 * @throws IllegalArgumentException when there are not as many stamps as labels
	 */
	public void addFrame(List<String> labels, long[] stamps, long endStamp, long[] cpuStamps, long cpuEndStamp) {
		if (labels.size() != stamps.length || cpuStamps != null && labels.size() != cpuStamps.length) {
			throw new IllegalArgumentException(labels.size() + " labels but " + stamps.length + " timestamps"
				+ (cpuStamps == null ? "" : " and " + cpuStamps.length + " CPU timestamps"));
		}
		if (labels.isEmpty()) {
			return;
		}
		for (int i = 0; i < stamps.length; i++) {
			String key = keyFor(labels.get(i));
			// A counter that went backwards (a driver quirk) must not make a stage negative and the others look longer.
			long nanos = Math.max(0L, (i + 1 < stamps.length ? stamps[i + 1] : endStamp) - stamps[i]);
			nanosByLabel.merge(key, nanos, Long::sum);
			totalNanos += nanos;
			if (cpuStamps != null) {
				long cpuNanos = Math.max(0L, (i + 1 < cpuStamps.length ? cpuStamps[i + 1] : cpuEndStamp) - cpuStamps[i]);
				cpuNanosByLabel.merge(key, cpuNanos, Long::sum);
			}
		}
		hasCpu |= cpuStamps != null;
		frames++;
	}

	private String keyFor(String label) {
		return nanosByLabel.containsKey(label) || nanosByLabel.size() < MAX_LABELS ? label : OTHER;
	}

	public int frames() {
		return frames;
	}

	/** The average length of a frame in milliseconds; 0 with no frames. */
	public double frameMillis() {
		return frames == 0 ? 0.0 : totalNanos / NANOS_PER_MILLI / frames;
	}

	/** Every stage with its average per frame, the longest (on the GPU or the CPU) first; ties keep the order they were first marked in. */
	public List<Entry> averages() {
		if (frames == 0) {
			return List.of();
		}
		List<Entry> entries = new ArrayList<>(nanosByLabel.size());
		for (Map.Entry<String, Long> stage : nanosByLabel.entrySet()) {
			double share = totalNanos == 0 ? 0.0 : (double) stage.getValue() / totalNanos;
			double cpuMillis = cpuNanosByLabel.getOrDefault(stage.getKey(), 0L) / NANOS_PER_MILLI / frames;
			entries.add(new Entry(stage.getKey(), stage.getValue() / NANOS_PER_MILLI / frames, share, cpuMillis));
		}
		entries.sort(Comparator.comparingDouble(Entry::longest).reversed());
		return List.copyOf(entries);
	}

	/** A line for the frame and one for each of the {@code top} longest stages, ready for the log. */
	public List<String> describe(int top) {
		if (frames == 0) {
			return List.of("GPU timers: no frames measured");
		}
		double frameMillis = frameMillis();
		List<String> lines = new ArrayList<>();
		lines.add(String.format(Locale.ROOT, "GPU %.2f ms/frame (%d FPS) over %d frame(s)", frameMillis,
			frameMillis > 0 ? Math.round(MILLIS_PER_SECOND / frameMillis) : 0, frames));
		averages().stream().limit(top).forEach(entry -> lines.add(hasCpu
			? String.format(Locale.ROOT, "  %6.2f ms GPU  %3d%%  %6.2f ms CPU  %s", entry.millis(),
				Math.round(entry.share() * PERCENT), entry.cpuMillis(), entry.label())
			: String.format(Locale.ROOT, "  %6.2f ms  %3d%%  %s", entry.millis(), Math.round(entry.share() * PERCENT),
				entry.label())));
		return List.copyOf(lines);
	}

	/** Forgets everything, to start a new window. */
	public void reset() {
		nanosByLabel.clear();
		cpuNanosByLabel.clear();
		totalNanos = 0;
		frames = 0;
		hasCpu = false;
	}
}
