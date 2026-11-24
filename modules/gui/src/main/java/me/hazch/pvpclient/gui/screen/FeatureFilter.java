package me.hazch.pvpclient.gui.screen;

import java.text.Normalizer;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import me.hazch.pvpclient.core.module.FeatureCategory;

/**
 * Which cards the module screen shows: one category (or all) and a search that ignores case and accents and
 * matches every word of the query in the name or description.
 */
final class FeatureFilter {

	private FeatureFilter() {
	}

	/** @param category null for every category */
	static List<Card> filter(List<Card> cards, FeatureCategory category, String query) {
		String[] words = fold(query).trim().split("\\s+");
		return cards.stream()
			.filter(card -> category == null || card.category() == category)
			.filter(card -> matches(card, words))
			.toList();
	}

	/** Cards per category, in category order, leaving out empty ones. */
	static Map<FeatureCategory, Integer> counts(List<Card> cards) {
		Map<FeatureCategory, Integer> counts = new EnumMap<>(FeatureCategory.class);
		for (Card card : cards) {
			counts.merge(card.category(), 1, Integer::sum);
		}
		return counts;
	}

	private static boolean matches(Card card, String[] words) {
		String text = fold(card.name() + " " + card.description());
		for (String word : words) {
			if (!word.isEmpty() && !text.contains(word)) {
				return false;
			}
		}
		return true;
	}

	static String fold(String text) {
		String decomposed = Normalizer.normalize(text, Normalizer.Form.NFD);
		return decomposed.replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
	}
}
