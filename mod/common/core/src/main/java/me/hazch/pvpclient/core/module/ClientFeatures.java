package me.hazch.pvpclient.core.module;

import java.util.List;
import java.util.Objects;

/** Every {@link Feature} of the modules that started, for the module screen. Empty until start-up finishes. */
public final class ClientFeatures {

	private static volatile List<ModuleFeature> all = List.of();

	private ClientFeatures() {
	}

	public static void install(List<ModuleFeature> features) {
		all = List.copyOf(Objects.requireNonNull(features, "features"));
	}

	public static List<ModuleFeature> all() {
		return all;
	}
}
