package me.hazch.pvpclient.core.config;

import java.util.List;
import java.util.Objects;

/**
 * Global access to the loaded {@link ConfigStore} for code that cannot receive it by injection (mixins).
 * Before the store is installed every option reads as its default.
 */
public final class ClientConfig {

	private static volatile ConfigStore store;

	private ClientConfig() {
	}

	public static void install(ConfigStore loaded) {
		store = Objects.requireNonNull(loaded, "loaded");
	}

	public static <T> T get(Option<T> option) {
		ConfigStore current = store;
		return current == null ? option.defaultValue() : current.get(option);
	}

	/** The options forced for this run by {@code -Dpvpclient.opt.*}, as {@code path=value}; none before the store is installed. */
	public static List<String> sessionOverrides() {
		ConfigStore current = store;
		return current == null ? List.of() : current.sessionOverrides();
	}

	public static <T> void set(Option<T> option, T value) {
		ConfigStore current = store;
		if (current == null) {
			throw new IllegalStateException("Config not loaded yet");
		}
		current.set(option, value);
	}
}
