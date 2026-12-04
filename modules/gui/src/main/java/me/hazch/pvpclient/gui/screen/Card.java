package me.hazch.pvpclient.gui.screen;

import java.util.ArrayList;
import java.util.List;

import me.hazch.pvpclient.core.hud.ModuleHudElement;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.core.module.FeatureKey;
import me.hazch.pvpclient.core.module.ModuleFeature;
import me.hazch.pvpclient.core.module.Setting;

/** One card of the module screen: a module {@link Feature} or a HUD element (category HUD, switch = shown). */
sealed interface Card permits Card.FeatureCard, Card.HudCard {

	String key();

	String name();

	String description();

	FeatureCategory category();

	boolean advantage();

	/** Settings of its own. */
	List<Setting> settings();

	/** The keys it uses, changed in the same panel. */
	default List<FeatureKey> keys() {
		return List.of();
	}

	/** Whether there is anything to open its settings for. */
	default boolean isConfigurable() {
		return this instanceof HudCard || !settings().isEmpty() || !keys().isEmpty();
	}

	/** Features first (in module order), then HUD elements. */
	static List<Card> of(List<ModuleFeature> features, List<ModuleHudElement> elements) {
		List<Card> cards = new ArrayList<>(features.size() + elements.size());
		features.forEach(feature -> cards.add(new FeatureCard(feature)));
		elements.forEach(element -> cards.add(new HudCard(element)));
		return List.copyOf(cards);
	}

	record FeatureCard(ModuleFeature entry) implements Card {

		@Override
		public String key() {
			return entry.key();
		}

		@Override
		public String name() {
			return entry.feature().name();
		}

		@Override
		public String description() {
			return entry.feature().description();
		}

		@Override
		public FeatureCategory category() {
			return entry.feature().category();
		}

		@Override
		public boolean advantage() {
			return entry.feature().advantage();
		}

		@Override
		public List<Setting> settings() {
			return entry.feature().settings();
		}

		@Override
		public List<FeatureKey> keys() {
			return entry.feature().keys();
		}
	}

	record HudCard(ModuleHudElement element) implements Card {

		@Override
		public String key() {
			return element.key();
		}

		@Override
		public String name() {
			return element.element().name();
		}

		@Override
		public String description() {
			return element.element().description();
		}

		@Override
		public FeatureCategory category() {
			return FeatureCategory.HUD;
		}

		@Override
		public boolean advantage() {
			return false;
		}

		@Override
		public List<Setting> settings() {
			return element.element().settings();
		}
	}
}
