package me.hazch.pvpclient.visual.shaderpack.properties;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import me.hazch.pvpclient.visual.shaderpack.preprocess.ConditionEvaluator;
import me.hazch.pvpclient.visual.shaderpack.preprocess.PropertiesPreprocessor;
import me.hazch.pvpclient.visual.shaderpack.source.PackException;
import me.hazch.pvpclient.visual.shaderpack.source.PackText;

/**
 * The settings of a pack's {@code shaders/shaders.properties}. Conditionals in the file see the Minecraft macros and
 * the pack's option macros, except for the keys that describe the menu ({@code screen*}, {@code profile*},
 * {@code sliders}) and {@code version}, {@code oldLighting}, {@code separateAo}: those must not change with the options.
 *
 * <p>The file comes from a downloaded pack, so a condition that cannot be evaluated never throws: it counts as false
 * and is listed in {@link #problems()}.
 */
public final class ShaderProperties {

	private static final List<String> OPTION_INDEPENDENT_PREFIXES =
		List.of("version", "oldLighting", "separateAo", "sliders", "profile", "screen");
	private static final int DEFAULT_COLUMNS = 2;
	private static final String COLUMNS = "columns";
	private static final String PROGRAM_PREFIX = "program.";
	private static final String ENABLED_SUFFIX = ".enabled";

	private final Map<String, String> values;
	private final Map<String, List<String>> profiles;
	private final Map<String, Boolean> programStates;
	private final List<String> problems;

	private ShaderProperties(Map<String, String> values, Map<String, Boolean> programStates, List<String> problems) {
		this.values = values;
		this.profiles = readProfiles(values);
		this.programStates = programStates;
		this.problems = problems;
	}

	/** {@code minecraftMacros} are always defined; {@code optionMacros} come from the player's option choices. */
	public static ShaderProperties parse(String text, Map<String, String> minecraftMacros, Map<String, String> optionMacros) {
		Map<String, String> everything = new HashMap<>(minecraftMacros);
		everything.putAll(optionMacros);
		Set<String> problems = new LinkedHashSet<>();
		Map<String, String> general = read(text, everything, problems);
		Map<String, String> independent = read(text, minecraftMacros, problems);
		Map<String, String> merged = new LinkedHashMap<>();
		general.forEach((key, value) -> {
			if (!isOptionIndependent(key)) {
				merged.put(key, value);
			}
		});
		independent.forEach((key, value) -> {
			if (isOptionIndependent(key)) {
				merged.put(key, value);
			}
		});
		Map<String, Boolean> programStates = evaluatePrograms(merged, everything, problems);
		return new ShaderProperties(Collections.unmodifiableMap(merged), programStates, List.copyOf(problems));
	}

	/** What is wrong with the file (a condition that cannot be evaluated, unbalanced directives), or empty. */
	public List<String> problems() {
		return problems;
	}

	/** The entries whose key starts with one of {@code prefixes}, in the order the file gives them. */
	public Map<String, String> entriesStartingWith(String... prefixes) {
		Map<String, String> found = new LinkedHashMap<>();
		values.forEach((key, value) -> {
			for (String prefix : prefixes) {
				if (key.startsWith(prefix)) {
					found.put(key, value);
					break;
				}
			}
		});
		return Collections.unmodifiableMap(found);
	}

	public Optional<String> get(String key) {
		return Optional.ofNullable(values.get(key));
	}

	/** {@code true} or {@code false}; anything else, or no entry, gives {@code defaultValue}. */
	public boolean flag(String key, boolean defaultValue) {
		String value = values.get(key);
		if ("true".equals(value)) {
			return true;
		}
		if ("false".equals(value)) {
			return false;
		}
		return defaultValue;
	}

	/** The options shown as sliders. */
	public Set<String> sliders() {
		return new LinkedHashSet<>(words(values.get("sliders")));
	}

	/** The items of a screen: {@code ""} is the main one. Empty if the pack defines no such screen. */
	public List<ScreenEntry> screen(String name) {
		String key = name.isEmpty() ? "screen" : "screen." + name;
		return words(values.get(key)).stream().map(ScreenEntry::parse).toList();
	}

	/** The columns of a screen ({@code ""} is the main one), two unless the pack says otherwise. */
	public int screenColumns(String name) {
		String key = name.isEmpty() ? "screen." + COLUMNS : "screen." + name + "." + COLUMNS;
		try {
			return Math.max(1, Integer.parseInt(values.getOrDefault(key, String.valueOf(DEFAULT_COLUMNS)).strip()));
		} catch (NumberFormatException e) {
			return DEFAULT_COLUMNS;
		}
	}

	/** The names of the sub-screens, in the order the file declares them. */
	public List<String> screenNames() {
		List<String> names = new ArrayList<>();
		for (String key : values.keySet()) {
			if (!key.startsWith("screen.")) {
				continue;
			}
			String name = key.substring("screen.".length());
			if (!name.equals(COLUMNS) && !name.endsWith("." + COLUMNS)) {
				names.add(name);
			}
		}
		return names;
	}

	/** Each profile with its items, in declaration order. */
	public Map<String, List<String>> profiles() {
		return profiles;
	}

	/**
	 * Whether {@code program.<name>.enabled} holds with the macros this file was read with. Programs without that
	 * entry are enabled; one whose condition cannot be evaluated is not (and is listed in {@link #problems()}).
	 */
	public boolean programEnabled(String program) {
		return programStates.getOrDefault(program, true);
	}

	private static Map<String, Boolean> evaluatePrograms(Map<String, String> values, Map<String, String> macros, Set<String> problems) {
		Map<String, Boolean> states = new HashMap<>();
		ConditionEvaluator.Budget budget = new ConditionEvaluator.Budget();
		values.forEach((key, condition) -> {
			if (key.startsWith(PROGRAM_PREFIX) && key.endsWith(ENABLED_SUFFIX) && key.length() > PROGRAM_PREFIX.length() + ENABLED_SUFFIX.length()) {
				String program = key.substring(PROGRAM_PREFIX.length(), key.length() - ENABLED_SUFFIX.length());
				try {
					states.put(program, ConditionEvaluator.evaluate(condition, macros, budget));
				} catch (IllegalArgumentException e) {
					PackText.addProblem(problems, key + ": " + e.getMessage());
					states.put(program, false);
				}
			}
		});
		return Map.copyOf(states);
	}

	private static Map<String, List<String>> readProfiles(Map<String, String> values) {
		Map<String, List<String>> profiles = new LinkedHashMap<>();
		values.forEach((key, value) -> {
			if (key.startsWith("profile.") && key.length() > "profile.".length()) {
				profiles.put(key.substring("profile.".length()), words(value));
			}
		});
		return Collections.unmodifiableMap(profiles);
	}

	private static boolean isOptionIndependent(String key) {
		return OPTION_INDEPENDENT_PREFIXES.stream().anyMatch(key::startsWith);
	}

	private static List<String> words(String value) {
		if (value == null || value.isBlank()) {
			return List.of();
		}
		return List.of(value.strip().split("\\s+"));
	}

	/** The {@code key=value} lines that apply under {@code macros}; a file with unbalanced directives reads as empty. */
	private static Map<String, String> read(String text, Map<String, String> macros, Set<String> problems) {
		List<String> found = new ArrayList<>();
		String lines;
		try {
			lines = PropertiesPreprocessor.process(text, macros, found);
		} catch (PackException e) {
			PackText.addProblem(problems, e.getMessage());
			return Map.of();
		}
		found.forEach(problem -> PackText.addProblem(problems, problem));
		return parseLines(lines);
	}

	/** A trailing backslash continues the line. */
	private static Map<String, String> parseLines(String text) {
		Map<String, String> read = new LinkedHashMap<>();
		StringBuilder logical = new StringBuilder();
		for (String line : (Iterable<String>) text.lines()::iterator) {
			String stripped = line.strip();
			if (stripped.endsWith("\\")) {
				logical.append(stripped, 0, stripped.length() - 1);
				continue;
			}
			logical.append(stripped);
			put(read, logical.toString());
			logical.setLength(0);
		}
		if (logical.length() > 0) {
			put(read, logical.toString());
		}
		return read;
	}

	private static void put(Map<String, String> into, String line) {
		if (line.isBlank() || line.startsWith("#") || line.startsWith("!")) {
			return;
		}
		int equals = line.indexOf('=');
		if (equals > 0) {
			into.put(line.substring(0, equals).strip(), line.substring(equals + 1).strip());
		}
	}
}
