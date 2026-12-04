package me.hazch.pvpclient.visual.shaderpack.properties;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import me.hazch.pvpclient.visual.shaderpack.option.OptionValues;
import me.hazch.pvpclient.visual.shaderpack.option.ShaderOption;
import me.hazch.pvpclient.visual.shaderpack.option.ShaderOption.Kind;

/**
 * Applies the {@code profile.NAME} entries of {@code shaders.properties}. An item is {@code OPTION:value},
 * {@code OPTION=value}, {@code OPTION} (switch on), {@code !OPTION} (switch off), {@code profile.OTHER} (apply
 * another profile first) or {@code !program.NAME} (disable a program). A profile may copy others, up to
 * {@link #MAX_NESTING} levels deep; a profile that ends up copying itself is skipped.
 */
public final class ProfileResolver {

	static final int MAX_NESTING = 8;
	/**
	 * How many items one {@link #apply} goes through in all. Nesting is limited, breadth is not: a profile that copies
	 * a few others, each copying a few more, applies a few to the power of eight items from a few hundred bytes of text.
	 */
	static final int MAX_ITEMS = 10_000;
	/** How many profiles {@link #current} tries; a pack has a handful. */
	static final int MAX_PROFILES_TRIED = 64;

	private static final String PROFILE_PREFIX = "profile.";
	private static final String PROGRAM_PREFIX = "!program.";

	private ProfileResolver() {
	}

	/**
	 * The result of a profile.
	 *
	 * @param values           the options after the profile
	 * @param disabledPrograms the programs the profile switches off
	 * @param optionsSet       how many option items it contained, itself and through the profiles it copies
	 */
	public record Result(OptionValues values, Set<String> disabledPrograms, int optionsSet) {
	}

	public static Result apply(ShaderProperties properties, String profile, OptionValues base, List<ShaderOption> options) {
		Map<String, ShaderOption> byName = new HashMap<>();
		options.forEach(option -> byName.putIfAbsent(option.name(), option));
		Set<String> disabled = new LinkedHashSet<>();
		int[] counters = {0, MAX_ITEMS};
		OptionValues values = applyProfile(properties, profile, base, byName, disabled, new HashSet<>(), counters, 0);
		return new Result(values, Collections.unmodifiableSet(disabled), counters[0]);
	}

	/**
	 * The first profile that sets at least one option and would change nothing if applied now: the one the options
	 * already match.
	 */
	public static Optional<String> current(ShaderProperties properties, OptionValues values, List<ShaderOption> options) {
		return properties.profiles().keySet().stream().limit(MAX_PROFILES_TRIED)
			.filter(profile -> matches(properties, profile, values, options))
			.findFirst();
	}

	/** Whether applying {@code profile} now would change nothing, and the profile sets at least one option. */
	public static boolean matches(ShaderProperties properties, String profile, OptionValues values, List<ShaderOption> options) {
		Result result = apply(properties, profile, values, options);
		return result.optionsSet() > 0
			&& options.stream().allMatch(option -> result.values().valueOf(option).equals(values.valueOf(option)));
	}

	/** {@code counters} is {option items applied so far, items still allowed}. */
	private static OptionValues applyProfile(ShaderProperties properties, String profile, OptionValues base,
			Map<String, ShaderOption> options, Set<String> disabled, Set<String> active, int[] counters, int nesting) {
		List<String> items = properties.profiles().get(profile);
		if (items == null || nesting > MAX_NESTING || !active.add(profile)) {
			return base;
		}
		OptionValues values = base;
		for (String item : items) {
			if (counters[1]-- <= 0) {
				break;
			}
			if (item.startsWith(PROFILE_PREFIX)) {
				values = applyProfile(properties, item.substring(PROFILE_PREFIX.length()), values, options, disabled,
					active, counters, nesting + 1);
			} else if (item.startsWith(PROGRAM_PREFIX)) {
				disabled.add(item.substring(PROGRAM_PREFIX.length()));
			} else {
				counters[0]++;
				values = applyOption(item, values, options);
			}
		}
		// Only the profiles being applied right now count as a loop; the same one may be copied again later.
		active.remove(profile);
		return values;
	}

	private static OptionValues applyOption(String item, OptionValues values, Map<String, ShaderOption> options) {
		boolean off = item.startsWith("!");
		String text = off ? item.substring(1) : item;
		int separator = indexOfSeparator(text);
		String name = separator < 0 ? text : text.substring(0, separator);
		ShaderOption option = options.get(name);
		if (option == null) {
			return values;
		}
		String value;
		if (separator >= 0 && !off) {
			value = text.substring(separator + 1);
		} else if (option.kind() == Kind.SWITCH && separator < 0) {
			value = String.valueOf(!off);
		} else {
			return values;
		}
		return option.accepts(value) ? values.with(name, value) : values;
	}

	private static int indexOfSeparator(String item) {
		int colon = item.indexOf(':');
		int equals = item.indexOf('=');
		if (colon < 0) {
			return equals;
		}
		return equals < 0 ? colon : Math.min(colon, equals);
	}
}
