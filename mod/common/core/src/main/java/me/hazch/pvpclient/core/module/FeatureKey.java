package me.hazch.pvpclient.core.module;

import java.util.Objects;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import me.hazch.pvpclient.core.lang.ClientLang;

/**
 * A key a {@link Feature} uses, which the player can change from its card. The game stores it with its other keys,
 * so the Controls screen always shows the same.
 *
 * <p>The label is the Spanish fallback; the player sees {@link #displayLabel()}, kept in the language files under
 * {@code featureKey.<module>.<feature>.<id>} once {@link ModuleFeature} gives the key its owner.
 *
 * @param id       names the key within its feature, for the language files; never change it
 * @param binding  the game's own key binding ({@code KeyBinding} on 1.8.9, {@code KeyMapping} on 26.x), which only
 *                 that version's settings screen reads; asked when needed: bindings are registered after the modules
 *                 start; null until then
 * @param required whether it must always have a key (the one that opens the client's own screens)
 * @param labelKey where the language files keep the label, or empty until the key has an owner
 */
public record FeatureKey(String id, String label, Supplier<?> binding, boolean required, String labelKey) {

	private static final Pattern ID = Pattern.compile("[A-Za-z0-9]{1,40}");

	public FeatureKey {
		Objects.requireNonNull(binding, "binding");
		Objects.requireNonNull(labelKey, "labelKey");
		if (id == null || !ID.matcher(id).matches()) {
			throw new IllegalArgumentException("Key id must be 1-40 letters or digits: " + id);
		}
		if (label == null || label.isBlank() || label.length() > Setting.MAX_LABEL) {
			throw new IllegalArgumentException("Key label must be 1-" + Setting.MAX_LABEL + " characters: " + label);
		}
	}

	public FeatureKey(String id, String label, Supplier<?> binding, boolean required) {
		this(id, label, binding, required, "");
	}

	/** A key the player may also leave without a binding. */
	public FeatureKey(String id, String label, Supplier<?> binding) {
		this(id, label, binding, false);
	}

	/** The same key, labelled in the language files under its feature's {@code ownerKey}. */
	public FeatureKey under(String ownerKey) {
		return new FeatureKey(id, label, binding, required, "featureKey." + ownerKey + "." + id);
	}

	/** The label in the game's language. */
	public String displayLabel() {
		return labelKey.isEmpty() ? label : ClientLang.text(labelKey, label);
	}
}
