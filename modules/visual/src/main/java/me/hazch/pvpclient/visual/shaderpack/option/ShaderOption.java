package me.hazch.pvpclient.visual.shaderpack.option;

import java.util.List;
import java.util.regex.Pattern;

/**
 * One setting a shader pack exposes, found in its source files.
 *
 * @param name         the macro or constant name
 * @param kind         a switch (on or off) or a value picked from a list
 * @param form         whether the source holds it as a {@code #define} or as a {@code const} declaration
 * @param defaultValue what the source has: {@code "true"}/{@code "false"} for a switch, else the value
 * @param values       the allowed values; empty when the pack lists none (the option is then not offered)
 * @param comment      the text after {@code //}, without the value list: the option's tooltip
 * @param conflicting  the source declares it more than once with different defaults, so it cannot be changed
 */
public record ShaderOption(
	String name, Kind kind, Form form, String defaultValue, List<String> values, String comment, boolean conflicting) {

	/** What a value written into the source may look like when the pack gives no list: a plain number or word. */
	private static final Pattern PLAIN_VALUE = Pattern.compile("[A-Za-z0-9_.+\\-]+");

	public enum Kind { SWITCH, VALUE }

	public enum Form { DEFINE, CONST }

	public ShaderOption {
		values = List.copyOf(values);
	}

	/** Whether the player has something to choose. */
	public boolean hasChoices() {
		return !conflicting && (kind == Kind.SWITCH || values.size() > 1);
	}

	/**
	 * Whether {@code value} is one this option can take. Values end up in GLSL, so without a list from the pack only
	 * plain numbers and words are accepted; an option that cannot be changed accepts nothing.
	 */
	public boolean accepts(String value) {
		if (conflicting) {
			return false;
		}
		if (kind == Kind.SWITCH) {
			return value.equals("true") || value.equals("false");
		}
		return values.isEmpty() ? PLAIN_VALUE.matcher(value).matches() : values.contains(value);
	}

	ShaderOption asConflicting() {
		return new ShaderOption(name, kind, form, defaultValue, values, comment, true);
	}
}
