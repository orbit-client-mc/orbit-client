package me.hazch.pvpclient.core.module;

import java.util.Objects;
import java.util.regex.Pattern;

/** Validation shared by the {@link Feature} records. */
final class FeatureChecks {

	private static final Pattern ID = Pattern.compile("[A-Za-z0-9]{1,40}");

	private FeatureChecks() {
	}

	static void common(String id, String name, String description, FeatureCategory category) {
		Objects.requireNonNull(category, "category");
		if (id == null || !ID.matcher(id).matches()) {
			throw new IllegalArgumentException("Feature id must be 1-40 letters or digits: " + id);
		}
		requireText(name, Feature.MAX_NAME, "name");
		requireText(description, Feature.MAX_DESCRIPTION, "description");
	}

	private static void requireText(String value, int max, String what) {
		if (value == null || value.isBlank() || value.length() > max) {
			throw new IllegalArgumentException("Feature " + what + " must be 1-" + max + " characters: " + value);
		}
	}
}
