package me.hazch.pvpclient.nametags;

import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Prepared name tag text, reused while everything that went into preparing it stays equal. The game
 * builds a new component for every name on every frame, so entries are found by content.
 *
 * @param <P> the prepared text; a type parameter so the rules can be tested without a font
 */
final class NameTagTextCache<P> {
	static final long IDLE_LIMIT_NANOS = 5_000_000_000L;
	private static final int MAX_ENTRIES = 4096;

	/**
	 * Every argument of {@code Font.prepareText}. Pose, light and display mode are applied while
	 * drawing, so they are not part of it. {@code font} is compared by identity.
	 */
	record Key(Object font, Component text, float x, float y, int color, boolean shadow, int backgroundColor) {
		/** Cheaper than the generated one, see {@link TextHash}. Equality is still the generated, full one. */
		@Override
		public int hashCode() {
			int hash = font.hashCode();
			hash = 31 * hash + TextHash.of(text);
			hash = 31 * hash + Float.hashCode(x);
			hash = 31 * hash + Float.hashCode(y);
			hash = 31 * hash + color;
			hash = 31 * hash + Boolean.hashCode(shadow);
			return 31 * hash + backgroundColor;
		}
	}

	private final RecentCache<Key, P> entries = new RecentCache<>(MAX_ENTRIES, IDLE_LIMIT_NANOS);
	private Object language;

	/** Call once before a batch of lookups. */
	void beginPass(long now, Object currentLanguage) {
		if (currentLanguage != language) {
			language = currentLanguage;
			entries.clear();
		}
		entries.evictIdle(now);
	}

	/** The prepared text, or {@code null}. */
	P lookup(Key key, long now) {
		return entries.get(key, now);
	}

	/**
	 * Keeps {@code prepared} if the text is safe to reuse.
	 *
	 * @param sequence the visual order text that {@code prepared} was built from
	 * @return whether it was kept
	 */
	boolean store(Key key, FormattedCharSequence sequence, P prepared, long now) {
		if (!TextCacheRules.isStable(key.text()) || TextCacheRules.isObfuscated(sequence)) {
			return false;
		}
		entries.put(key, prepared, now);
		return true;
	}

	void forget(Key key) {
		entries.remove(key);
	}

	void invalidate() {
		entries.clear();
	}

	int size() {
		return entries.size();
	}
}
