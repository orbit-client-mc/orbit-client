package me.hazch.pvpclient.core.module;

import java.util.List;
import java.util.Objects;

import me.hazch.pvpclient.core.lang.ClientLang;

/**
 * A {@link Feature} with the id of the module that declared it. A value class rather than a record only so that the
 * keys, looked up for every card on every frame of the module screen, are built once.
 */
public final class ModuleFeature {

	private final String moduleId;
	private final Feature feature;
	private final String key;
	private final String nameKey;
	private final String descriptionKey;
	private final List<FeatureKey> keys;

	public ModuleFeature(String moduleId, Feature feature) {
		this.moduleId = Objects.requireNonNull(moduleId, "moduleId");
		this.feature = Objects.requireNonNull(feature, "feature");
		this.key = moduleId + "." + feature.id();
		this.nameKey = "feature." + key + ".name";
		this.descriptionKey = "feature." + key + ".description";
		this.keys = feature.keys().stream().map(featureKey -> featureKey.under(key)).toList();
	}

	public String moduleId() {
		return moduleId;
	}

	public Feature feature() {
		return feature;
	}

	/** Unique across the client, for example {@code "pvp.removeHitDelay"}. */
	public String key() {
		return key;
	}

	/** Where language files keep its name: {@code feature.<key>.name}. */
	public String nameKey() {
		return nameKey;
	}

	/** Where language files keep its description: {@code feature.<key>.description}. */
	public String descriptionKey() {
		return descriptionKey;
	}

	/** The name in the game's language, or as the module wrote it. */
	public String name() {
		return ClientLang.text(nameKey, feature.name());
	}

	/** The description in the game's language, or as the module wrote it. */
	public String description() {
		return ClientLang.text(descriptionKey, feature.description());
	}

	/** Its keys, each labelled in the language files under this card. */
	public List<FeatureKey> keys() {
		return keys;
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof ModuleFeature that && moduleId.equals(that.moduleId) && feature.equals(that.feature);
	}

	@Override
	public int hashCode() {
		return Objects.hash(moduleId, feature);
	}

	@Override
	public String toString() {
		return "ModuleFeature[moduleId=" + moduleId + ", feature=" + feature + "]";
	}
}
