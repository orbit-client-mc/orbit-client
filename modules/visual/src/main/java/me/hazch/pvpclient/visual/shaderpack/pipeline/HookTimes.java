package me.hazch.pvpclient.visual.shaderpack.pipeline;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * How often the code the pack puts inside the game's own drawing runs, and how long the render thread spends in it: the cost the
 * pack adds to a stage on the CPU, apart from what the game would do anyway. Not thread safe: the render thread only.
 */
public final class HookTimes {

	private static final double NANOS_PER_MILLI = 1_000_000.0;

	/** The calls and nanoseconds of one hook. */
	private static final class Total {
		long calls;
		long nanos;
	}

	private final Map<String, Total> totals = new LinkedHashMap<>();

	/** One run of {@code hook} that took {@code nanos}. */
	public void add(String hook, long nanos) {
		Total total = totals.computeIfAbsent(hook, name -> new Total());
		total.calls++;
		total.nanos += Math.max(0L, nanos);
	}

	/** One line with each hook's calls and milliseconds per frame, over {@code frames} frames (a count below 1 is taken as 1). */
	public String describe(int frames) {
		if (totals.isEmpty()) {
			return "pack hooks: none ran";
		}
		int divisor = Math.max(1, frames);
		return "pack hooks, per frame on the render thread: " + totals.entrySet().stream()
			.map(entry -> String.format(Locale.ROOT, "%s %d calls %.2f ms", entry.getKey(),
				Math.round((double) entry.getValue().calls / divisor), entry.getValue().nanos / NANOS_PER_MILLI / divisor))
			.collect(Collectors.joining("; "));
	}

	public void reset() {
		totals.clear();
	}
}
