package me.hazch.pvpclient.visual.shaderpack.settings;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import me.hazch.pvpclient.visual.shaderpack.option.ShaderOption;
import me.hazch.pvpclient.visual.shaderpack.properties.ScreenEntry;
import me.hazch.pvpclient.visual.shaderpack.properties.ShaderProperties;

/**
 * Lays out the screens of a pack's settings the way {@code shaders.properties} describes them: {@code screen} is the main one,
 * {@code screen.NAME} the others, {@code [NAME]} links to one, {@code *} stands for the options no screen places. A pack without
 * {@code screen} shows every option on the main screen. Names the pack does not declare are skipped, and an option appears once
 * however often the pack's files declare it.
 *
 * <p>A pack's screens usually leave out some options that can still be changed. The main screen ends with a link to
 * {@link #OTHERS}, a screen of their own, unless the pack shows them itself with {@code *}.
 */
public final class SettingsLayout {

	/** The name of the screen with the options the pack's screens do not place; no pack screen can be called this. */
	public static final String OTHERS = "\0others";

	private SettingsLayout() {
	}

	/** The cells of {@code screen} ({@code ""} is the main one). */
	public static List<SettingsCell> cells(String screen, List<ShaderOption> options, ShaderProperties properties) {
		Map<String, ShaderOption> byName = distinct(options);
		if (screen.equals(OTHERS)) {
			return unplaced(byName, placedOnAnyScreen(properties));
		}
		List<ScreenEntry> entries = properties.screen(screen);
		boolean hasProfiles = !properties.profiles().isEmpty();
		if (screen.isEmpty() && entries.isEmpty()) {
			List<SettingsCell> all = new ArrayList<>();
			if (hasProfiles) {
				all.add(new SettingsCell.ProfileSelector());
			}
			all.addAll(unplaced(byName, Set.of()));
			return all;
		}
		Set<String> screens = new HashSet<>(properties.screenNames());
		Set<String> placed = placedOnAnyScreen(properties);
		List<SettingsCell> cells = new ArrayList<>();
		for (ScreenEntry entry : entries) {
			switch (entry.kind()) {
				case OPTION -> {
					ShaderOption option = byName.get(entry.name());
					if (option != null) {
						cells.add(new SettingsCell.Setting(option));
					}
				}
				case SCREEN -> {
					if (screens.contains(entry.name())) {
						cells.add(new SettingsCell.Link(entry.name()));
					}
				}
				case PROFILE -> {
					if (hasProfiles) {
						cells.add(new SettingsCell.ProfileSelector());
					}
				}
				case EMPTY -> cells.add(new SettingsCell.Blank());
				case REST -> cells.addAll(unplaced(byName, placed));
			}
		}
		if (screen.isEmpty() && !hasStar(properties) && !unplaced(byName, placed).isEmpty()) {
			cells.add(new SettingsCell.Link(OTHERS));
		}
		return cells;
	}

	/** How many columns {@code screen} has: the pack's number, two if it gives none. */
	public static int columns(String screen, ShaderProperties properties) {
		return properties.screenColumns(screen);
	}

	/** The options that can be changed and are not in {@code placed}, in the pack's order. */
	private static List<SettingsCell> unplaced(Map<String, ShaderOption> byName, Set<String> placed) {
		return byName.values().stream()
			.filter(option -> option.hasChoices() && !placed.contains(option.name()))
			.<SettingsCell>map(SettingsCell.Setting::new)
			.toList();
	}

	/** Whether a screen the player can reach has a {@code *}, which shows the options no screen places. */
	private static boolean hasStar(ShaderProperties properties) {
		return reachableScreens(properties).stream()
			.anyMatch(screen -> properties.screen(screen).stream().anyMatch(entry -> entry.kind() == ScreenEntry.Kind.REST));
	}

	/** The screens the player gets to from the main one by following links; a screen nothing links to is never shown. */
	private static List<String> reachableScreens(ShaderProperties properties) {
		Set<String> declared = new HashSet<>(properties.screenNames());
		Set<String> reached = new LinkedHashSet<>();
		ArrayDeque<String> pending = new ArrayDeque<>(List.of(""));
		while (!pending.isEmpty()) {
			String screen = pending.poll();
			if (!reached.add(screen)) {
				continue;
			}
			for (ScreenEntry entry : properties.screen(screen)) {
				if (entry.kind() == ScreenEntry.Kind.SCREEN && declared.contains(entry.name())) {
					pending.add(entry.name());
				}
			}
		}
		return List.copyOf(reached);
	}

	/** Every option name a screen the player can reach lists. */
	private static Set<String> placedOnAnyScreen(ShaderProperties properties) {
		Set<String> placed = new HashSet<>();
		for (String screen : reachableScreens(properties)) {
			for (ScreenEntry entry : properties.screen(screen)) {
				if (entry.kind() == ScreenEntry.Kind.OPTION) {
					placed.add(entry.name());
				}
			}
		}
		return placed;
	}

	/** The first declaration of each name, in order. */
	static Map<String, ShaderOption> distinct(List<ShaderOption> options) {
		Map<String, ShaderOption> byName = new LinkedHashMap<>();
		options.forEach(option -> byName.putIfAbsent(option.name(), option));
		return byName;
	}
}
