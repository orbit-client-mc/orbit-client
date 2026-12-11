package me.hazch.pvpclient.performance.cache;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

class KeyedCacheTest {

	@Test
	void computesOnceWhileTheKeyStaysTheSame() {
		KeyedCache<String, String> cache = new KeyedCache<>();
		AtomicInteger computed = new AtomicInteger();

		String first = cache.get("§cRed§r hazch", () -> "value" + computed.incrementAndGet());
		String second = cache.get("§cRed§r hazch", () -> "value" + computed.incrementAndGet());

		assertThat(first).isEqualTo("value1").isSameAs(second);
		assertThat(computed).hasValue(1);
	}

	@Test
	void recomputesWhenTheKeyChanges() {
		KeyedCache<Long, String> cache = new KeyedCache<>();

		cache.get(1L, () -> "tick 1");
		String next = cache.get(2L, () -> "tick 2");

		assertThat(next).isEqualTo("tick 2");
	}

	@Test
	void nullKeyIsAValidKey() {
		KeyedCache<String, String> cache = new KeyedCache<>();
		AtomicInteger computed = new AtomicInteger();

		cache.get(null, () -> "a" + computed.incrementAndGet());
		cache.get(null, () -> "a" + computed.incrementAndGet());

		assertThat(computed).hasValue(1);
	}

	@Test
	void tickKeysCompareTheSourceByIdentity() {
		Object objective = new Object();

		assertThat(new KeyedCache.TickKey(5, objective)).isEqualTo(new KeyedCache.TickKey(5, objective));
		assertThat(new KeyedCache.TickKey(5, objective)).isNotEqualTo(new KeyedCache.TickKey(6, objective));
		assertThat(new KeyedCache.TickKey(5, objective)).isNotEqualTo(new KeyedCache.TickKey(5, new Object()));
	}
}
