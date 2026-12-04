package me.hazch.pvpclient.core.module;

import java.util.Objects;

/** A {@link Feature} with the id of the module that declared it. */
public record ModuleFeature(String moduleId, Feature feature) {

	public ModuleFeature {
		Objects.requireNonNull(moduleId, "moduleId");
		Objects.requireNonNull(feature, "feature");
	}

	/** Unique across the client, for example {@code "pvp.removeHitDelay"}. */
	public String key() {
		return moduleId + "." + feature.id();
	}
}
