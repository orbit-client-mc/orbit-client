package me.hazch.pvpclient.core.config;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/**
 * A typed, validated configuration option stored at {@code <section>.<key>} in {@code pvpclient.json}.
 * Modules declare their options as constants and expose them through {@code ClientModule#options()}.
 */
public sealed interface Option<T> permits Option.Bool, Option.Choice, Option.IntRange, Option.Rgb {

	String section();

	String key();

	T defaultValue();

	boolean accepts(T value);

	/** Parses a stored value; empty when it has the wrong type or is out of range. */
	Optional<T> decode(JsonElement json);

	JsonElement encode(T value);

	default String path() {
		return section() + "." + key();
	}

	static Bool bool(String section, String key, boolean defaultValue) {
		return new Bool(section, key, defaultValue);
	}

	static <E extends Enum<E>> Choice<E> choice(String section, String key, Class<E> type, E defaultValue) {
		return new Choice<>(section, key, type, defaultValue);
	}

	static IntRange intRange(String section, String key, int min, int max, int defaultValue) {
		return new IntRange(section, key, min, max, defaultValue);
	}

	static Rgb rgb(String section, String key, int defaultValue) {
		return new Rgb(section, key, defaultValue);
	}

	private static void requireName(String value, String what) {
		if (value == null || !value.matches("[a-z][A-Za-z0-9]*")) {
			throw new IllegalArgumentException(what + " must be camelCase: " + value);
		}
	}

	record Bool(String section, String key, Boolean defaultValue) implements Option<Boolean> {
		public Bool {
			requireName(section, "section");
			requireName(key, "key");
			Objects.requireNonNull(defaultValue, "defaultValue");
		}

		@Override
		public boolean accepts(Boolean value) {
			return value != null;
		}

		@Override
		public Optional<Boolean> decode(JsonElement json) {
			return json != null && json.isJsonPrimitive() && json.getAsJsonPrimitive().isBoolean()
				? Optional.of(json.getAsBoolean())
				: Optional.empty();
		}

		@Override
		public JsonElement encode(Boolean value) {
			return new JsonPrimitive(value);
		}
	}

	/** Stored as the lower-case constant name, e.g. {@code "vanilla"}. */
	record Choice<E extends Enum<E>>(String section, String key, Class<E> type, E defaultValue) implements Option<E> {
		public Choice {
			requireName(section, "section");
			requireName(key, "key");
			Objects.requireNonNull(type, "type");
			Objects.requireNonNull(defaultValue, "defaultValue");
		}

		@Override
		public boolean accepts(E value) {
			return value != null;
		}

		@Override
		public Optional<E> decode(JsonElement json) {
			if (json == null || !json.isJsonPrimitive() || !json.getAsJsonPrimitive().isString()) {
				return Optional.empty();
			}
			String name = json.getAsString().toUpperCase(Locale.ROOT);
			for (E constant : type.getEnumConstants()) {
				if (constant.name().equals(name)) {
					return Optional.of(constant);
				}
			}
			return Optional.empty();
		}

		@Override
		public JsonElement encode(E value) {
			return new JsonPrimitive(value.name().toLowerCase(Locale.ROOT));
		}
	}

	record IntRange(String section, String key, int min, int max, Integer defaultValue) implements Option<Integer> {
		public IntRange {
			requireName(section, "section");
			requireName(key, "key");
			if (min > max || defaultValue == null || defaultValue < min || defaultValue > max) {
				throw new IllegalArgumentException("Invalid range for " + section + "." + key);
			}
		}

		@Override
		public boolean accepts(Integer value) {
			return value != null && value >= min && value <= max;
		}

		@Override
		public Optional<Integer> decode(JsonElement json) {
			if (json == null || !json.isJsonPrimitive() || !json.getAsJsonPrimitive().isNumber()) {
				return Optional.empty();
			}
			double number = json.getAsDouble();
			if (number != Math.rint(number)) {
				return Optional.empty();
			}
			int value = (int) number;
			return accepts(value) && value == number ? Optional.of(value) : Optional.empty();
		}

		@Override
		public JsonElement encode(Integer value) {
			return new JsonPrimitive(value);
		}
	}

	/** A colour without alpha, {@code 0xRRGGBB}; stored as {@code "#rrggbb"}. */
	record Rgb(String section, String key, Integer defaultValue) implements Option<Integer> {

		private static final int MAX = 0xFFFFFF;
		private static final Pattern HEX = Pattern.compile("#[0-9A-Fa-f]{6}");

		public Rgb {
			requireName(section, "section");
			requireName(key, "key");
			if (defaultValue == null || defaultValue < 0 || defaultValue > MAX) {
				throw new IllegalArgumentException("Invalid colour for " + section + "." + key);
			}
		}

		@Override
		public boolean accepts(Integer value) {
			return value != null && value >= 0 && value <= MAX;
		}

		@Override
		public Optional<Integer> decode(JsonElement json) {
			if (json == null || !json.isJsonPrimitive() || !json.getAsJsonPrimitive().isString()) {
				return Optional.empty();
			}
			String text = json.getAsString();
			if (!HEX.matcher(text).matches()) {
				return Optional.empty();
			}
			return Optional.of(Integer.parseInt(text.substring(1), 16));
		}

		@Override
		public JsonElement encode(Integer value) {
			return new JsonPrimitive(String.format(Locale.ROOT, "#%06x", value));
		}
	}
}
