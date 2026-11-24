package me.hazch.pvpclient.performance.cache;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Keeps the last computed value and recomputes it only when the key changes. Used for things vanilla
 * rebuilds every frame although their inputs change far less often. Render thread only.
 */
public final class KeyedCache<K, V> {

	private K key;
	private V value;
	private boolean filled;

	public V get(K currentKey, Supplier<? extends V> compute) {
		if (!filled || !Objects.equals(key, currentKey)) {
			value = compute.get();
			key = currentKey;
			filled = true;
		}
		return value;
	}

	/** "Same client tick, same object": for values that may lag at most one tick (50 ms). */
	public record TickKey(long tick, Object source) {
		@Override
		public boolean equals(Object other) {
			return other instanceof TickKey that && tick == that.tick && source == that.source;
		}

		@Override
		public int hashCode() {
			return Long.hashCode(tick) * 31 + System.identityHashCode(source);
		}
	}
}
