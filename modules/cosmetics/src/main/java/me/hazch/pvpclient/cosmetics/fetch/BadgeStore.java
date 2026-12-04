package me.hazch.pvpclient.cosmetics.fetch;

import java.io.IOException;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import me.hazch.pvpclient.cosmetics.list.BadgeKind;
import me.hazch.pvpclient.cosmetics.list.BadgeList;
import me.hazch.pvpclient.cosmetics.list.BadgeListReader;
import me.hazch.pvpclient.cosmetics.list.RejectedListException;

/**
 * The list in use. One thread loads and accepts lists; the render thread only asks {@link #kindOf}, which reads an
 * immutable snapshot and creates nothing.
 */
public final class BadgeStore {

	private final BadgeListReader reader;
	private final Optional<BadgeCache> cache;
	private volatile BadgeList current = BadgeList.EMPTY;

	public BadgeStore(BadgeListReader reader, Optional<BadgeCache> cache) {
		this.reader = Objects.requireNonNull(reader, "reader");
		this.cache = Objects.requireNonNull(cache, "cache");
	}

	/** The player's badge, or null. */
	public BadgeKind kindOf(UUID player) {
		return current.entries().get(player);
	}

	public int size() {
		return current.entries().size();
	}

	/** A cached list that no longer verifies throws and is left to be replaced by the next good one. */
	public void loadCache() throws IOException {
		if (cache.isEmpty()) {
			return;
		}
		Optional<SignedList> saved = cache.get().read();
		if (saved.isEmpty()) {
			return;
		}
		try {
			current = reader.read(saved.get().list(), saved.get().signature(), current.sequence());
		} catch (RejectedListException e) {
			// Written by an older version, signed with a retired key or damaged: the next download replaces it.
		}
	}

	/**
	 * Starts using {@code signed} and saves it.
	 *
	 * @throws RejectedListException when it must not be used
	 * @throws IOException when it is in use but could not be saved
	 */
	public void accept(SignedList signed) throws IOException {
		current = reader.read(signed.list(), signed.signature(), current.sequence());
		if (cache.isPresent()) {
			cache.get().write(signed);
		}
	}
}
