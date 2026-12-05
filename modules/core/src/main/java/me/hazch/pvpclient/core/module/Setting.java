package me.hazch.pvpclient.core.module;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.lang.ClientLang;

/**
 * One row of a settings panel (opened from a module card or a HUD element): a stored {@link Option} with the
 * label the player sees and how its values are written ("80 %", "Vertical"). The option must also be listed in
 * the module's {@code options()} so it is loaded and saved. A setting that only applies sometimes says when with
 * {@link #shownWhen}.
 *
 * <p>The label and value texts written here are the Spanish fallback. What the player sees comes from
 * {@link #displayLabel()} and {@link #displayValue}, looked up in the language files under {@link #labelKey()}
 * ({@code setting.<section>.<key>} of the option unless {@link #withLabelKey} shares one), its {@code .unit}, and one
 * key per choice ({@code .<constant in camel case>}).
 *
 * @param unit the unit after numbers, or empty; only used by {@link Kind#UNIT}
 */
public record Setting(Option<?> option, String label, Function<Object, String> valueText, BooleanSupplier visible,
		String labelKey, Kind kind, String unit) {

	public static final int MAX_LABEL = 40;

	/** How values are written, which decides what of them is translated. */
	public enum Kind {
		/** As they are: numbers, on/off, colours. */
		PLAIN,
		/** A number and a unit; the unit is translated when it is a word. */
		UNIT,
		/** One of an enum's constants; each has its own key. */
		CHOICE
	}

	public Setting {
		Objects.requireNonNull(option, "option");
		Objects.requireNonNull(valueText, "valueText");
		Objects.requireNonNull(visible, "visible");
		Objects.requireNonNull(labelKey, "labelKey");
		Objects.requireNonNull(kind, "kind");
		Objects.requireNonNull(unit, "unit");
		if (label == null || label.isBlank() || label.length() > MAX_LABEL) {
			throw new IllegalArgumentException("Setting label must be 1-" + MAX_LABEL + " characters: " + label);
		}
	}

	/** A setting that always applies, keyed by its option. */
	public Setting(Option<?> option, String label, Function<Object, String> valueText) {
		this(option, label, valueText, () -> true, keyOf(option), Kind.PLAIN, "");
	}

	/** The same setting, with a row only while {@code condition} holds; asked every time the panel is drawn. */
	public Setting shownWhen(BooleanSupplier condition) {
		return new Setting(option, label, valueText, condition, labelKey, kind, unit);
	}

	/**
	 * The same setting under another key, for rows many elements share (their box, their text), so that each text is
	 * translated once.
	 */
	public Setting withLabelKey(String key) {
		return new Setting(option, label, valueText, visible, key, kind, unit);
	}

	public boolean isShown() {
		return visible.getAsBoolean();
	}

	/** The label in the game's language. */
	public String displayLabel() {
		return ClientLang.text(labelKey, label);
	}

	/** How {@code value} is written in the game's language. */
	public String displayValue(Object value) {
		return switch (kind) {
			case PLAIN -> valueText.apply(value);
			case UNIT -> value + " " + (translatesUnit(unit) ? ClientLang.text(labelKey + ".unit", unit) : unit);
			case CHOICE -> ClientLang.text(choiceKey((Enum<?>) value), valueText.apply(value));
		};
	}

	/** Where the language files keep the name of one choice. */
	public String choiceKey(Enum<?> constant) {
		return labelKey + "." + camelCase(constant.name());
	}

	/** Values shown as they are (numbers, on/off, colours). */
	public static Setting of(Option<?> option, String label) {
		return new Setting(option, label, String::valueOf);
	}

	/** A number with a unit after it, for example {@code "%"} or {@code "px"}. */
	public static Setting of(Option.IntRange option, String label, String unit) {
		Objects.requireNonNull(unit, "unit");
		return new Setting(option, label, value -> value + " " + unit, () -> true, keyOf(option), Kind.UNIT, unit);
	}

	/** A choice whose constants are named by {@code names}. */
	public static <E extends Enum<E>> Setting of(Option.Choice<E> option, String label, Function<E, String> names) {
		Objects.requireNonNull(names, "names");
		return new Setting(option, label, value -> names.apply(option.type().cast(value)), () -> true, keyOf(option),
			Kind.CHOICE, "");
	}

	/** {@code setting.<section>.<key>} of the option. */
	public static String keyOf(Option<?> option) {
		return "setting." + option.section() + "." + option.key();
	}

	/** {@code BOTTOM_RIGHT} becomes {@code bottomRight}, so keys keep to letters and digits. */
	public static String camelCase(String constant) {
		StringBuilder out = new StringBuilder(constant.length());
		boolean upper = false;
		for (char c : constant.toCharArray()) {
			if (c == '_') {
				upper = out.length() > 0;
			} else {
				out.append(upper ? Character.toUpperCase(c) : Character.toLowerCase(c));
				upper = false;
			}
		}
		return out.toString();
	}

	/** Whether a unit is a word to translate ({@code "fotogramas"}), not a symbol ({@code "%"}, {@code "px"}). */
	public static boolean translatesUnit(String unit) {
		return unit.length() > 2 && unit.chars().anyMatch(Character::isLetter);
	}
}
