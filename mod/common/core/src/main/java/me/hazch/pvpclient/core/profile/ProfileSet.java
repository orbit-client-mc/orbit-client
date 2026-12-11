package me.hazch.pvpclient.core.profile;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The profiles, in the order they are listed, and which one is active. Immutable.
 *
 * <p>An inactive profile has a snapshot. The active one has none, because its settings are the live files, except
 * while {@code isApplying}: then its snapshot still has to reach those files.
 */
record ProfileSet(List<Entry> entries, String active, boolean isApplying) {

	record Entry(String name, ProfileSnapshot saved) {
		Entry {
			Objects.requireNonNull(name, "name");
		}
	}

	ProfileSet {
		entries = List.copyOf(entries);
		Objects.requireNonNull(active, "active");
	}

	static ProfileSet single(String name) {
		return new ProfileSet(List.of(new Entry(name, null)), name, false);
	}

	List<String> names() {
		return entries.stream().map(Entry::name).toList();
	}

	Optional<Entry> find(String name) {
		return entries.stream().filter(entry -> entry.name().equals(name)).findFirst();
	}

	/** Stores {@code live} in the profile that stops being active; {@code target}'s snapshot is left to be applied. */
	ProfileSet switchedTo(String target, ProfileSnapshot live) {
		List<Entry> next = entries.stream()
			.map(entry -> entry.name().equals(active) ? new Entry(entry.name(), live) : entry)
			.toList();
		return new ProfileSet(next, target, true);
	}

	/** The active profile's snapshot is now in the live files, so it is no longer needed. */
	ProfileSet applied() {
		List<Entry> next = entries.stream()
			.map(entry -> entry.name().equals(active) ? new Entry(entry.name(), null) : entry)
			.toList();
		return new ProfileSet(next, active, false);
	}

	/** A new active profile that starts as a copy of the live settings, which the one left behind keeps. */
	ProfileSet withCopy(String name, ProfileSnapshot live) {
		List<Entry> next = new ArrayList<>(switchedTo(name, live).entries());
		next.add(new Entry(name, null));
		return new ProfileSet(next, name, false);
	}

	ProfileSet renamed(String from, String to) {
		List<Entry> next = entries.stream()
			.map(entry -> entry.name().equals(from) ? new Entry(to, entry.saved()) : entry)
			.toList();
		return new ProfileSet(next, active.equals(from) ? to : active, isApplying);
	}

	/** Without a profile that is not the active one. */
	ProfileSet without(String name) {
		if (active.equals(name)) {
			throw new IllegalStateException("Cannot remove the active profile " + name);
		}
		return new ProfileSet(entries.stream().filter(entry -> !entry.name().equals(name)).toList(), active, isApplying);
	}
}
