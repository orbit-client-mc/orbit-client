package me.hazch.pvpclient.visual.shaderpack.blocks;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import me.hazch.pvpclient.visual.shaderpack.preprocess.PropertiesPreprocessor;
import me.hazch.pvpclient.visual.shaderpack.source.PackException;
import me.hazch.pvpclient.visual.shaderpack.source.PackText;

/**
 * A pack's {@code block.properties}: the ids its programs see as {@code mc_Entity}, each with the blocks that have it
 * ({@code block.10031 = tallgrass}). Read leniently: a token that is not a block, or an id that makes no sense, is noted
 * in {@link #problems()} and left out, and the rest of the file is used.
 *
 * <p>Nothing here knows Minecraft; deciding which game blocks a selector means is up to whoever has the block registry.
 */
public final class BlockProperties {

	/** Most selectors kept in all, a real pack has a few hundred; a hostile file could have millions. */
	public static final int MAX_SELECTORS = 20_000;
	private static final int MAX_ID = 0xFFFF;
	private static final String KEY_PREFIX = "block.";
	private static final String MINECRAFT = "minecraft";
	private static final Pattern NAME = Pattern.compile("[a-z0-9_-]{1,64}");
	private static final Pattern NUMBER = Pattern.compile("[0-9]{1,5}");

	private final Map<Integer, List<BlockSelector>> blocks;
	private final List<String> problems;

	private BlockProperties(Map<Integer, List<BlockSelector>> blocks, List<String> problems) {
		this.blocks = blocks;
		this.problems = List.copyOf(problems);
	}

	/** No ids at all, for a pack that has no {@code block.properties}. */
	public static BlockProperties none() {
		return new BlockProperties(Map.of(), List.of());
	}

	/** {@code macros} are the ones the pack's conditions can test, such as {@code MC_VERSION}. */
	public static BlockProperties parse(String text, Map<String, String> macros) {
		List<String> problems = new ArrayList<>();
		String lines;
		try {
			lines = PropertiesPreprocessor.process(text, macros, problems);
		} catch (PackException e) {
			PackText.addProblem(problems, "block.properties: " + e.getMessage());
			return new BlockProperties(Map.of(), problems);
		}
		Map<Integer, List<BlockSelector>> blocks = new LinkedHashMap<>();
		int[] total = {0};
		for (String line : logicalLines(lines)) {
			readLine(line, blocks, total, problems);
		}
		return new BlockProperties(blocks, problems);
	}

	/** The ids the file gives, in the order it gives them. */
	public List<Integer> ids() {
		return List.copyOf(blocks.keySet());
	}

	public List<BlockSelector> selectorsOf(int id) {
		return blocks.getOrDefault(id, List.of());
	}

	public boolean isEmpty() {
		return blocks.isEmpty();
	}

	public List<String> problems() {
		return problems;
	}

	/** A trailing backslash continues the line. */
	private static List<String> logicalLines(String text) {
		List<String> lines = new ArrayList<>();
		StringBuilder logical = new StringBuilder();
		for (String line : (Iterable<String>) text.lines()::iterator) {
			String stripped = line.strip();
			if (stripped.endsWith("\\")) {
				logical.append(stripped, 0, stripped.length() - 1).append(' ');
				continue;
			}
			logical.append(stripped);
			lines.add(logical.toString());
			logical.setLength(0);
		}
		if (logical.length() > 0) {
			lines.add(logical.toString());
		}
		return lines;
	}

	private static void readLine(String line, Map<Integer, List<BlockSelector>> blocks, int[] total, List<String> problems) {
		if (line.isBlank() || line.startsWith("#") || line.startsWith("!")) {
			return;
		}
		int equals = line.indexOf('=');
		if (equals <= 0) {
			return;
		}
		String key = line.substring(0, equals).strip();
		if (!key.startsWith(KEY_PREFIX)) {
			return;
		}
		String idText = key.substring(KEY_PREFIX.length());
		if (!NUMBER.matcher(idText).matches() || Integer.parseInt(idText) > MAX_ID) {
			PackText.addProblem(problems, "block.properties: '" + key + "' is not an id between 0 and " + MAX_ID);
			return;
		}
		int id = Integer.parseInt(idText);
		List<BlockSelector> selectors = new ArrayList<>();
		String value = line.substring(equals + 1).strip();
		for (String token : value.isEmpty() ? new String[0] : value.split("\\s+")) {
			if (total[0] >= MAX_SELECTORS) {
				PackText.addProblem(problems, "block.properties: more than " + MAX_SELECTORS + " blocks; the rest are ignored");
				break;
			}
			BlockSelector selector = selector(token, problems);
			if (selector != null) {
				selectors.add(selector);
				total[0]++;
			}
		}
		if (selectors.isEmpty()) {
			return;
		}
		if (blocks.containsKey(id)) {
			PackText.addProblem(problems, "block.properties: block." + id + " is given twice; the last line is used");
			total[0] -= blocks.get(id).size();
		}
		blocks.put(id, List.copyOf(selectors));
	}

	/** {@code name}, {@code namespace:name}, either followed by {@code :property=value[,value]} any number of times, or {@code id[:meta]}. */
	private static BlockSelector selector(String token, List<String> problems) {
		String[] parts = token.split(":", -1);
		int first = 1;
		if (NUMBER.matcher(parts[0]).matches()) {
			int meta = BlockSelector.ANY;
			if (parts.length > 1 && NUMBER.matcher(parts[1]).matches()) {
				meta = Integer.parseInt(parts[1]);
				first = 2;
			}
			return withProperties(BlockSelector.legacy(Integer.parseInt(parts[0]), meta, Map.of()), parts, first, token, problems);
		}
		String namespace = MINECRAFT;
		String name = parts[0].toLowerCase(Locale.ROOT);
		if (parts.length > 1 && !parts[1].contains("=")) {
			namespace = parts[0].toLowerCase(Locale.ROOT);
			name = parts[1].toLowerCase(Locale.ROOT);
			first = 2;
		}
		if (!NAME.matcher(namespace).matches() || !NAME.matcher(name).matches()) {
			PackText.addProblem(problems, "block.properties: '" + token + "' is not a block");
			return null;
		}
		return withProperties(BlockSelector.named(namespace, name, Map.of()), parts, first, token, problems);
	}

	/** {@code base} asking also for the {@code property=value[,value]} parts from {@code first} on; null if one is not valid. */
	private static BlockSelector withProperties(BlockSelector base, String[] parts, int first, String token, List<String> problems) {
		Map<String, Set<String>> properties = new LinkedHashMap<>();
		for (int i = first; i < parts.length; i++) {
			int equals = parts[i].indexOf('=');
			String property = equals < 0 ? "" : parts[i].substring(0, equals).toLowerCase(Locale.ROOT);
			String values = equals < 0 ? "" : parts[i].substring(equals + 1).toLowerCase(Locale.ROOT);
			Set<String> allowed = new LinkedHashSet<>();
			for (String one : values.split(",", -1)) {
				if (!NAME.matcher(one).matches()) {
					allowed = null;
					break;
				}
				allowed.add(one);
			}
			if (!NAME.matcher(property).matches() || allowed == null) {
				PackText.addProblem(problems, "block.properties: '" + token + "' is not a block");
				return null;
			}
			properties.put(property, allowed);
		}
		return new BlockSelector(base.namespace(), base.name(), base.legacyId(), base.meta(), properties);
	}
}
