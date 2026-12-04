package me.hazch.pvpclient.core.module;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

import me.hazch.pvpclient.core.config.Option;

/**
 * One row of a settings panel (opened from a module card or a HUD element): a stored {@link Option} with the
 * label the player sees and how its values are written ("80 %", "Vertical"). The option must also be listed in
 * the module's {@code options()} so it is loaded and saved. A setting that only applies sometimes says when with
 * {@link #shownWhen}.
 */
public record Setting(Option<?> option, String label, Function<Object, String> valueText, BooleanSupplier visible) {

	public static final int MAX_LABEL = 40;

	public Setting {
		Objects.requireNonNull(option, "option");
		Objects.requireNonNull(valueText, "valueText");
		Objects.requireNonNull(visible, "visible");
		if (label == null || label.isBlank() || label.length() > MAX_LABEL) {
			throw new IllegalArgumentException("Setting label must be 1-" + MAX_LABEL + " characters: " + label);
		}
	}

	/** A setting that always applies. */
	public Setting(Option<?> option, String label, Function<Object, String> valueText) {
		this(option, label, valueText, () -> true);
	}

	/** The same setting, with a row only while {@code condition} holds; asked every time the panel is drawn. */
	public Setting shownWhen(BooleanSupplier condition) {
		return new Setting(option, label, valueText, condition);
	}

	public boolean isShown() {
		return visible.getAsBoolean();
	}

	/** Values shown as they are (numbers, on/off, colours). */
	public static Setting of(Option<?> option, String label) {
		return new Setting(option, label, String::valueOf);
	}

	/** A number with a unit after it, for example {@code "%"} or {@code "px"}. */
	public static Setting of(Option.IntRange option, String label, String unit) {
		return new Setting(option, label, value -> value + " " + unit);
	}

	/** A choice whose constants are named by {@code names}. */
	public static <E extends Enum<E>> Setting of(Option.Choice<E> option, String label, Function<E, String> names) {
		Objects.requireNonNull(names, "names");
		return new Setting(option, label, value -> names.apply(option.type().cast(value)));
	}
}
