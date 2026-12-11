package me.hazch.pvpclient.performance.profiler;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Time and call count per label, collected on the render thread for one measuring window. A label is an
 * entity type (its simple name) or a free name for a part of a draw ("modelo", "chat"...).
 */
public final class EntityTimes {

	public record Entry(String label, long nanos, int count) {
	}

	private static final class Bucket {
		private long nanos;
		private int count;
	}

	private final Map<String, Bucket> buckets = new HashMap<>();

	public void add(Class<?> type, long nanos) {
		add(type.getSimpleName(), nanos);
	}

	public void add(String label, long nanos) {
		Bucket bucket = buckets.computeIfAbsent(label, ignored -> new Bucket());
		bucket.nanos += nanos;
		bucket.count++;
	}

	/** The {@code limit} most expensive labels of this window, then starts a new window. */
	public List<Entry> drain(int limit) {
		List<Entry> entries = new ArrayList<>(buckets.size());
		buckets.forEach((label, bucket) -> entries.add(new Entry(label, bucket.nanos, bucket.count)));
		buckets.clear();
		entries.sort(Comparator.comparingLong(Entry::nanos).reversed());
		return entries.size() > limit ? List.copyOf(entries.subList(0, limit)) : List.copyOf(entries);
	}
}
