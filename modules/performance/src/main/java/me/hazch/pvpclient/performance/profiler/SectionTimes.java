package me.hazch.pvpclient.performance.profiler;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns the vanilla profiler's cumulative times per section ({@code "root.gameRenderer.level"} …) into what
 * each section costs by itself. A parent's total includes its children, so ranking totals would always put
 * {@code root} first; the self time (total minus direct children) points at the code that actually spends it.
 */
public final class SectionTimes {

	private static final String ROOT_PREFIX = "root.";

	public record Section(String name, long nanosPerFrame) {
	}

	private SectionTimes() {
	}

	/** Time added to each section between two snapshots of the cumulative totals; unchanged sections are dropped. */
	public static Map<String, Long> delta(Map<String, Long> previous, Map<String, Long> current) {
		Map<String, Long> delta = new HashMap<>();
		current.forEach((name, total) -> {
			long added = total - previous.getOrDefault(name, 0L);
			if (added > 0) {
				delta.put(name, added);
			}
		});
		return delta;
	}

	/** Total of each section minus the totals of its direct children. */
	public static Map<String, Long> selfTimes(Map<String, Long> totals) {
		Map<String, Long> self = new HashMap<>(totals);
		totals.forEach((name, total) -> {
			int dot = name.lastIndexOf('.');
			if (dot > 0) {
				self.computeIfPresent(name.substring(0, dot), (parent, time) -> time - total);
			}
		});
		return self;
	}

	/** The {@code limit} most expensive sections, averaged over {@code frames}, without the {@code root.} prefix. */
	public static List<Section> top(Map<String, Long> selfTimes, int frames, int limit) {
		int divisor = Math.max(1, frames);
		return selfTimes.entrySet().stream()
			.filter(entry -> entry.getValue() > 0)
			.sorted(Map.Entry.<String, Long>comparingByValue(Comparator.reverseOrder()))
			.limit(limit)
			.map(entry -> new Section(shortName(entry.getKey()), entry.getValue() / divisor))
			.toList();
	}

	private static String shortName(String name) {
		return name.startsWith(ROOT_PREFIX) ? name.substring(ROOT_PREFIX.length()) : name;
	}
}
