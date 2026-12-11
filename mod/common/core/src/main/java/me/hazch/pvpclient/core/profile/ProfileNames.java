package me.hazch.pvpclient.core.profile;

import java.util.Collection;
import java.util.Optional;

/** What a profile may be called: short, printable, and unlike any other even ignoring case. */
public final class ProfileNames {

	public static final int MAX_LENGTH = 24;

	public enum Problem {
		EMPTY, TOO_LONG, INVALID, TAKEN
	}

	private ProfileNames() {
	}

	/** Why {@code name} cannot be listed beside {@code others}; empty when it can. It is not trimmed here. */
	static Optional<Problem> problem(String name, Collection<String> others) {
		if (name.isBlank()) {
			return Optional.of(Problem.EMPTY);
		}
		if (name.length() > MAX_LENGTH) {
			return Optional.of(Problem.TOO_LONG);
		}
		// '§' starts a formatting code in the game's own text.
		if (!name.equals(name.strip()) || name.chars().anyMatch(chr -> Character.isISOControl(chr) || chr == '§')) {
			return Optional.of(Problem.INVALID);
		}
		return others.stream().anyMatch(name::equalsIgnoreCase) ? Optional.of(Problem.TAKEN) : Optional.empty();
	}

	/** {@code base}, or {@code base 2}, {@code base 3}… whichever is not taken yet. */
	static String firstFree(String base, Collection<String> others) {
		String name = base;
		for (int number = 2; others.stream().anyMatch(name::equalsIgnoreCase); number++) {
			name = base + " " + number;
		}
		return name;
	}
}
