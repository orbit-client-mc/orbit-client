package me.hazch.pvpclient.core.profile;

import java.util.Objects;
import java.util.Optional;

/** Global access to the loaded {@link ProfileStore} for the screens. Empty until start-up finishes. */
public final class ClientProfiles {

	private static volatile ProfileStore store;

	private ClientProfiles() {
	}

	public static void install(ProfileStore loaded) {
		store = Objects.requireNonNull(loaded, "loaded");
	}

	public static Optional<ProfileStore> get() {
		return Optional.ofNullable(store);
	}
}
