package me.hazch.pvpclient.visual.shaderpack.settings;

import java.util.List;
import me.hazch.pvpclient.visual.shaderpack.option.OptionValues;
import me.hazch.pvpclient.visual.shaderpack.option.ShaderOption;
import me.hazch.pvpclient.visual.shaderpack.option.ShaderOption.Kind;

/**
 * Changes the value of one option: step to the next or the previous (a switch toggles), set, reset, or slide along the list of
 * values. Every result is a new {@link OptionValues}; a value the option does not accept, or an option that cannot be changed,
 * leaves the values as they are. Choosing the pack's default drops the override instead of storing it.
 */
public final class OptionEditor {

	private OptionEditor() {
	}

	/** The next value for a positive {@code direction}, the previous for a negative one, wrapping around the list. */
	public static OptionValues step(ShaderOption option, OptionValues values, int direction) {
		if (!option.hasChoices()) {
			return values;
		}
		if (option.kind() == Kind.SWITCH) {
			return set(option, values, values.isOn(option) ? "false" : "true");
		}
		List<String> choices = option.values();
		int at = indexOf(option, values);
		int next;
		if (at < 0) {
			next = direction > 0 ? 0 : choices.size() - 1;
		} else {
			next = Math.floorMod(at + (direction > 0 ? 1 : -1), choices.size());
		}
		return set(option, values, choices.get(next));
	}

	public static OptionValues set(ShaderOption option, OptionValues values, String value) {
		if (!option.accepts(value)) {
			return values;
		}
		return value.equals(option.defaultValue()) ? values.without(option.name()) : values.with(option.name(), value);
	}

	public static OptionValues reset(ShaderOption option, OptionValues values) {
		return values.without(option.name());
	}

	/** Where the current value is in the option's list, -1 if it is not in it (or the option has no list). */
	public static int indexOf(ShaderOption option, OptionValues values) {
		return option.values().indexOf(values.valueOf(option));
	}

	/** Whether the option can be a slider: a value picked from several. */
	public static boolean canSlide(ShaderOption option) {
		return option.kind() == Kind.VALUE && option.hasChoices();
	}

	/** Where the current value is along the list, from 0 (first) to 1 (last). */
	public static double fractionOf(ShaderOption option, OptionValues values) {
		int at = indexOf(option, values);
		if (!canSlide(option) || at < 0) {
			return 0.0;
		}
		return (double) at / (option.values().size() - 1);
	}

	/** The value nearest to {@code fraction} (0 to 1; beyond that it is clamped) along the list. */
	public static OptionValues atFraction(ShaderOption option, OptionValues values, double fraction) {
		if (!canSlide(option)) {
			return values;
		}
		List<String> choices = option.values();
		double clamped = Math.max(0.0, Math.min(1.0, fraction));
		int at = (int) Math.round(clamped * (choices.size() - 1));
		return set(option, values, choices.get(at));
	}
}
