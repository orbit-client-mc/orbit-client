package me.hazch.pvpclient.visual.shaderpack.settings;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import me.hazch.pvpclient.visual.shaderpack.ShaderPack;
import me.hazch.pvpclient.visual.shaderpack.lang.PackLang;
import me.hazch.pvpclient.visual.shaderpack.option.OptionValues;
import me.hazch.pvpclient.visual.shaderpack.option.ShaderOption;
import me.hazch.pvpclient.visual.shaderpack.properties.ProfileResolver;
import me.hazch.pvpclient.visual.shaderpack.properties.ShaderProperties;
import me.hazch.pvpclient.visual.shaderpack.source.PackText;

/**
 * What the player can set in one pack, read once from the pack and then kept apart from it (so the zip can be closed): its options,
 * its texts, the layout of its screens, and the values chosen so far. Changing the values gives a new copy.
 *
 * <p>The screens and profiles of {@code shaders.properties} do not depend on the options, so they are read once. A profile that
 * also switches programs off is applied for its values only.
 */
public final class PackSettings {

	private final String packName;
	private final List<ShaderOption> options;
	private final PackLang lang;
	private final ShaderProperties properties;
	private final OptionValues values;
	/** The profile the player last applied, or null: kept while the values still match it, because a profile may contain another. */
	private final String appliedProfile;
	/** The profile the values match, or null. */
	private final String currentProfile;

	private PackSettings(String packName, List<ShaderOption> options, PackLang lang, ShaderProperties properties, OptionValues values,
			String appliedProfile) {
		this.packName = packName;
		this.options = options;
		this.lang = lang;
		this.properties = properties;
		this.values = withoutDefaults(values, options);
		this.appliedProfile = appliedProfile;
		this.currentProfile = appliedProfile != null && ProfileResolver.matches(properties, appliedProfile, this.values, options)
			? appliedProfile
			: ProfileResolver.current(properties, this.values, options).orElse(null);
	}

	/** The choices without the ones that say what the pack already has: the options file then holds only what differs. */
	private static OptionValues withoutDefaults(OptionValues values, List<ShaderOption> options) {
		OptionValues result = values;
		for (ShaderOption option : options) {
			if (option.defaultValue().equals(result.overrides().get(option.name()))) {
				result = result.without(option.name());
			}
		}
		return result;
	}

	/**
	 * @param packName   the name {@code PackDiscovery} gives the pack: the options file is kept under it
	 * @param saved      the player's saved choices
	 * @param extraMacros the macros of the GL context, as when the pack is run
	 * @param locale     the game's language, such as {@code es_ES}
	 */
	public static PackSettings read(String packName, ShaderPack pack, OptionValues saved, Map<String, String> extraMacros, String locale) {
		List<ShaderOption> distinct = List.copyOf(SettingsLayout.distinct(pack.options()).values());
		return new PackSettings(Objects.requireNonNull(packName, "packName"), distinct, pack.lang(locale),
			pack.properties(saved, extraMacros), saved, null);
	}

	public String packName() {
		return packName;
	}

	/** Each option once, in the pack's order. */
	public List<ShaderOption> options() {
		return options;
	}

	public PackLang lang() {
		return lang;
	}

	public ShaderProperties properties() {
		return properties;
	}

	public OptionValues values() {
		return values;
	}

	public Optional<ShaderOption> option(String name) {
		return options.stream().filter(option -> option.name().equals(name)).findFirst();
	}

	public PackSettings withValues(OptionValues newValues) {
		return new PackSettings(packName, options, lang, properties, newValues, appliedProfile);
	}

	/** Whether any option has a different value here than in {@code other}. */
	public boolean differsFrom(PackSettings other) {
		return options.stream().anyMatch(option -> !values.valueOf(option).equals(other.values.valueOf(option)));
	}

	/** The profile the values match, by its name in the pack's file. */
	public Optional<String> currentProfile() {
		return Optional.ofNullable(currentProfile);
	}

	/** The pack's name for the profile the values match; empty if they match none. */
	public Optional<String> profileLabel() {
		return currentProfile().map(profile -> PackText.display(lang.profileLabel(profile), OptionText.MAX_LENGTH));
	}

	/**
	 * Applies the next profile (the previous for a negative {@code direction}) over the current values. From values that match no
	 * profile it goes to the first, or the last.
	 */
	public PackSettings stepProfile(int direction) {
		List<String> names = List.copyOf(properties.profiles().keySet());
		if (names.isEmpty()) {
			return this;
		}
		int next;
		if (currentProfile == null) {
			next = direction > 0 ? 0 : names.size() - 1;
		} else {
			next = Math.floorMod(names.indexOf(currentProfile) + (direction > 0 ? 1 : -1), names.size());
		}
		String profile = names.get(next);
		return new PackSettings(packName, options, lang, properties,
			ProfileResolver.apply(properties, profile, values, options).values(), profile);
	}

	public List<SettingsCell> cells(String screen) {
		return SettingsLayout.cells(screen, options, properties);
	}
}
