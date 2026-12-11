package me.hazch.pvpclient.nametags;

import java.util.Iterator;
import java.util.LinkedHashMap;

/**
 * A bounded map that forgets what has not been used for a while. Times are {@code System.nanoTime()}
 * values and are only compared by subtraction. Not thread safe.
 */
final class RecentCache<K, V> {
	private static final class Entry<V> {
		private final V value;
		private long lastUsed;

		private Entry(V value, long lastUsed) {
			this.value = value;
			this.lastUsed = lastUsed;
		}
	}

	// Access order: iteration starts at the least recently used entry.
	private final LinkedHashMap<K, Entry<V>> entries = new LinkedHashMap<>(256, 0.75f, true);
	private final int maxEntries;
	private final long idleLimit;

	RecentCache(int maxEntries, long idleLimit) {
		this.maxEntries = maxEntries;
		this.idleLimit = idleLimit;
	}

	/** The stored value, or {@code null}. Finding it counts as a use. */
	V get(K key, long now) {
		Entry<V> entry = entries.get(key);
		if (entry == null) {
			return null;
		}
		entry.lastUsed = now;
		return entry.value;
	}

	void put(K key, V value, long now) {
		entries.put(key, new Entry<>(value, now));
		Iterator<K> oldest = entries.keySet().iterator();
		while (entries.size() > maxEntries) {
			oldest.next();
			oldest.remove();
		}
	}

	void evictIdle(long now) {
		Iterator<Entry<V>> oldest = entries.values().iterator();
		while (oldest.hasNext() && now - oldest.next().lastUsed > idleLimit) {
			oldest.remove();
		}
	}

	void remove(K key) {
		entries.remove(key);
	}

	void clear() {
		entries.clear();
	}

	int size() {
		return entries.size();
	}
}
