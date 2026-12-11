package me.hazch.pvpclient.core.module;

import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

import me.hazch.pvpclient.core.config.Option;

/**
 * One card of the module screen, declared by its module through {@code ClientModule#features()}: an on/off
 * {@link Toggle} backed by a stored option, or a {@link Key} the player presses. Either may carry
 * {@link Setting settings} and the {@link FeatureKey keys} it uses, opened from the card. Third-party modules list theirs the same way. Names and
 * descriptions are shown as written (keep them short: one line, two lines) unless a language file of the client has
 * {@code feature.<module>.<id>.name} or {@code .description}; the built-in modules' texts live in the repository's
 * {@code lang/<minecraft version>} files, and what is written here is only the fallback.
 */
public sealed interface Feature permits Feature.Toggle, Feature.Key {

	int MAX_NAME = 40;
	int MAX_DESCRIPTION = 120;

	/** Unique within its module. */
	String id();

	String name();

	String description();

	FeatureCategory category();

	/** True when servers may treat it as an unfair advantage; the screen marks it. */
	boolean advantage();

	/** Shown in the card's settings panel, in this order. */
	List<Setting> settings();

	/** The keys the player can change in the card's settings panel, after the settings. */
	List<FeatureKey> keys();

	static Toggle toggle(String id, String name, String description, FeatureCategory category, Option.Bool option) {
		return new Toggle(id, name, description, category, option, false, List.of(), List.of());
	}

	static Key key(String id, String name, String description, FeatureCategory category, Supplier<String> keyLabel) {
		return new Key(id, name, description, category, keyLabel, List.of(), List.of());
	}

	/** Switches a stored boolean option. */
	record Toggle(String id, String name, String description, FeatureCategory category, Option.Bool option,
			boolean advantage, List<Setting> settings, List<FeatureKey> keys) implements Feature {

		public Toggle {
			FeatureChecks.common(id, name, description, category);
			Objects.requireNonNull(option, "option");
			settings = List.copyOf(settings);
			keys = List.copyOf(keys);
		}

		public Toggle markedAsAdvantage() {
			return new Toggle(id, name, description, category, option, true, settings, keys);
		}

		public Toggle withSettings(Setting... more) {
			return new Toggle(id, name, description, category, option, advantage, List.of(more), keys);
		}

		public Toggle withKeys(FeatureKey... more) {
			return new Toggle(id, name, description, category, option, advantage, settings, List.of(more));
		}
	}

	/** Something done with a key; {@code keyLabel} gives the current binding (it can be rebound). */
	record Key(String id, String name, String description, FeatureCategory category, Supplier<String> keyLabel,
			List<Setting> settings, List<FeatureKey> keys) implements Feature {

		public Key {
			FeatureChecks.common(id, name, description, category);
			Objects.requireNonNull(keyLabel, "keyLabel");
			settings = List.copyOf(settings);
			keys = List.copyOf(keys);
		}

		@Override
		public boolean advantage() {
			return false;
		}

		public Key withSettings(Setting... more) {
			return new Key(id, name, description, category, keyLabel, List.of(more), keys);
		}

		public Key withKeys(FeatureKey... more) {
			return new Key(id, name, description, category, keyLabel, settings, List.of(more));
		}
	}
}
