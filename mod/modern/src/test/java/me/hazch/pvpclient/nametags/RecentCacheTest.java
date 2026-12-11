package me.hazch.pvpclient.nametags;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RecentCacheTest {
	private static final long IDLE_LIMIT = 100;

	@Test
	void returnsWhatWasStoredUnderAnEqualKey() {
		RecentCache<String, String> cache = new RecentCache<>(4, IDLE_LIMIT);

		cache.put(new String("a"), "uno", 0);

		assertThat(cache.get(new String("a"), 1)).isEqualTo("uno");
		assertThat(cache.get("b", 1)).isNull();
	}

	@Test
	void dropsTheLeastRecentlyUsedEntryWhenFull() {
		RecentCache<String, String> cache = new RecentCache<>(2, IDLE_LIMIT);
		cache.put("a", "1", 0);
		cache.put("b", "2", 1);
		cache.get("a", 2);

		cache.put("c", "3", 3);

		assertThat(cache.size()).isEqualTo(2);
		assertThat(cache.get("a", 4)).isEqualTo("1");
		assertThat(cache.get("b", 4)).isNull();
	}

	@Test
	void evictsOnlyEntriesIdleLongerThanTheLimit() {
		RecentCache<String, String> cache = new RecentCache<>(8, IDLE_LIMIT);
		cache.put("stale", "1", 0);
		cache.put("used", "2", 0);
		cache.get("used", 90);

		cache.evictIdle(150);

		assertThat(cache.get("stale", 151)).isNull();
		assertThat(cache.get("used", 151)).isEqualTo("2");
	}

	@Test
	void keepsAnEntryExactlyAtTheIdleLimit() {
		RecentCache<String, String> cache = new RecentCache<>(8, IDLE_LIMIT);
		cache.put("a", "1", 0);

		cache.evictIdle(IDLE_LIMIT);

		assertThat(cache.size()).isEqualTo(1);
	}

	@Test
	void worksWithClockValuesThatWrapAround() {
		RecentCache<String, String> cache = new RecentCache<>(8, IDLE_LIMIT);
		cache.put("a", "1", Long.MAX_VALUE - 10);

		cache.evictIdle(Long.MIN_VALUE + 10);

		assertThat(cache.size()).isEqualTo(1);
	}

	@Test
	void removeAndClearForgetEntries() {
		RecentCache<String, String> cache = new RecentCache<>(8, IDLE_LIMIT);
		cache.put("a", "1", 0);
		cache.put("b", "2", 0);

		cache.remove("a");
		assertThat(cache.get("a", 1)).isNull();

		cache.clear();
		assertThat(cache.size()).isEqualTo(0);
	}
}
