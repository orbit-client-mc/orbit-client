package me.hazch.pvpclient.cosmetics.fetch;

import java.io.IOException;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * One attempt to get the list. Whatever goes wrong, the list in use stays and nothing is thrown; each kind of
 * failure is reported once. Reports never quote what a list held. Background thread only.
 */
public final class BadgeUpdater implements BooleanSupplier {

	private final BadgeSource source;
	private final BadgeStore store;
	private final Consumer<String> warn;
	private final Set<String> reported = new HashSet<>();

	public BadgeUpdater(BadgeSource source, BadgeStore store, Consumer<String> warn) {
		this.source = Objects.requireNonNull(source, "source");
		this.store = Objects.requireNonNull(store, "store");
		this.warn = Objects.requireNonNull(warn, "warn");
	}

	@Override
	public boolean getAsBoolean() {
		try {
			store.accept(source.fetch());
			return true;
		} catch (IOException | RuntimeException e) {
			// A bug here must not end the schedule: an exception would stop every later attempt without a word.
			String failure = e.getClass().getSimpleName() + ": " + e.getMessage();
			if (reported.add(failure)) {
				warn.accept(failure);
			}
			return false;
		}
	}
}
