package me.hazch.pvpclient.core.module;

import java.util.Objects;
import java.util.function.Supplier;

import net.minecraft.client.options.KeyBinding;

/**
 * A key a {@link Feature} uses, which the player can change from its card. The game stores it with its other keys,
 * so the Controls screen always shows the same.
 *
 * @param binding  asked when needed: bindings are registered after the modules start; null until then
 * @param required whether it must always have a key (the one that opens the client's own screens)
 */
public record FeatureKey(String label, Supplier<KeyBinding> binding, boolean required) {

	public FeatureKey {
		Objects.requireNonNull(binding, "binding");
		if (label == null || label.isBlank() || label.length() > Setting.MAX_LABEL) {
			throw new IllegalArgumentException("Key label must be 1-" + Setting.MAX_LABEL + " characters: " + label);
		}
	}

	/** A key the player may also leave without a binding. */
	public FeatureKey(String label, Supplier<KeyBinding> binding) {
		this(label, binding, false);
	}
}
