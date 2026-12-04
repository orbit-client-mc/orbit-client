package me.hazch.pvpclient.visual.shaderpack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import me.hazch.pvpclient.visual.shaderpack.blocks.BlockProperties;
import me.hazch.pvpclient.visual.shaderpack.lang.PackLang;
import me.hazch.pvpclient.visual.shaderpack.option.OptionApplier;
import me.hazch.pvpclient.visual.shaderpack.option.OptionParser;
import me.hazch.pvpclient.visual.shaderpack.option.OptionValues;
import me.hazch.pvpclient.visual.shaderpack.option.ShaderOption;
import me.hazch.pvpclient.visual.shaderpack.preprocess.IncludeExpander;
import me.hazch.pvpclient.visual.shaderpack.preprocess.IncludeScanner;
import me.hazch.pvpclient.visual.shaderpack.preprocess.StandardMacros;
import me.hazch.pvpclient.visual.shaderpack.properties.ShaderProperties;
import me.hazch.pvpclient.visual.shaderpack.source.PackException;
import me.hazch.pvpclient.visual.shaderpack.source.PackPath;
import me.hazch.pvpclient.visual.shaderpack.source.PackSource;
import me.hazch.pvpclient.visual.shaderpack.source.PackText;

/**
 * A shader pack that has been read: which programs it has, which options it offers, and what is wrong with it.
 * Nothing here touches OpenGL; the sources it hands out are what the driver compiles later. The pack owns its
 * {@link PackSource}: close the pack, not the source, when it is no longer needed.
 */
public final class ShaderPack implements AutoCloseable {

	private static final List<String> PROGRAM_EXTENSIONS = List.of(".vsh", ".fsh", ".gsh", ".csh");
	private static final String PROPERTIES_FILE = PackPath.SHADERS + "/shaders.properties";
	private static final String BLOCK_PROPERTIES_FILE = PackPath.SHADERS + "/block.properties";
	/** A real pack has a few hundred program files and a few hundred options. */
	static final int MAX_PROGRAM_FILES = 1_000;
	/** The folder of the overworld's programs, the dimension a game starts in. */
	public static final String OVERWORLD = "world0";
	private static final java.util.regex.Pattern DIMENSION_FOLDER = java.util.regex.Pattern.compile("[a-z0-9-]{1,16}");
	static final int MAX_OPTIONS = 4_096;

	private final PackSource source;
	private final List<String> programs;
	private final List<ShaderOption> options;
	private final List<String> problems;
	/** Program file name to the path it is really read from. */
	private final Map<String, String> programPaths;

	private ShaderPack(PackSource source, List<String> programs, List<ShaderOption> options, List<String> problems,
			Map<String, String> programPaths) {
		this.source = source;
		this.programs = List.copyOf(programs);
		this.options = List.copyOf(options);
		this.problems = List.copyOf(problems);
		this.programPaths = Map.copyOf(programPaths);
	}

	/**
	 * Reads the pack's programs and finds its options, following every {@code #include}. A program that cannot be read
	 * is listed in {@link #problems()}; the rest of the pack still loads. Whether a {@code #define} is a switch is judged
	 * by the tests in all the pack's files together, so a switch may be defined in one file and tested in another.
	 *
	 * @throws PackException if there is no program at all, so this is not a shader pack
	 */
	public static ShaderPack load(PackSource source) {
		return load(source, OVERWORLD);
	}

	/**
	 * Like {@link #load(PackSource)} for another dimension. A pack may keep a dimension's programs in
	 * {@code shaders/<dimension>/} ({@code world0} is the overworld, {@code world-1} the nether, {@code world1} the
	 * end); a program there replaces the one of the same file name in {@code shaders/}, and the programs the dimension
	 * folder does not have come from {@code shaders/}.
	 */
	public static ShaderPack load(PackSource source, String dimension) {
		if (!DIMENSION_FOLDER.matcher(dimension).matches()) {
			throw new IllegalArgumentException("Not a dimension folder: " + dimension);
		}
		List<String> problems = new ArrayList<>();
		Map<String, String> paths = programFiles(source, dimension);
		if (paths.size() > MAX_PROGRAM_FILES) {
			PackText.addProblem(problems, "The pack has " + paths.size() + " shader files; only the first "
				+ MAX_PROGRAM_FILES + " are read");
			paths = new TreeMap<>(paths.entrySet().stream().limit(MAX_PROGRAM_FILES)
				.collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)));
		}
		Set<String> programs = new TreeSet<>();
		paths.keySet().stream()
			.filter(file -> file.endsWith(".vsh") || file.endsWith(".fsh"))
			.forEach(file -> programs.add(file.substring(0, file.length() - ".vsh".length())));
		if (programs.isEmpty()) {
			throw new PackException(source.name() + " is not a shader pack: no programs in its shaders folder");
		}
		IncludeScanner scanner = new IncludeScanner(source);
		Map<String, String> texts = new LinkedHashMap<>();
		for (String realPath : paths.values()) {
			try {
				scanner.scan(realPath, texts::putIfAbsent);
			} catch (PackException e) {
				PackText.addProblem(problems, e.getMessage());
			}
			if (scanner.isExhausted()) {
				// Every file after this would be read in full only to be refused.
				break;
			}
		}
		Set<String> tested = new HashSet<>();
		texts.values().forEach(text -> tested.addAll(OptionParser.namesTested(text)));
		List<List<ShaderOption>> perFile = new ArrayList<>();
		texts.values().forEach(text -> perFile.add(OptionParser.parse(text, tested)));
		List<ShaderOption> options = OptionParser.merge(perFile);
		if (options.size() > MAX_OPTIONS) {
			PackText.addProblem(problems, "The pack has " + options.size() + " options; only the first " + MAX_OPTIONS + " are used");
			options = options.subList(0, MAX_OPTIONS);
		}
		return new ShaderPack(source, new ArrayList<>(programs), options, problems, paths);
	}

	/** Program file names ({@code composite.fsh}) to where they really are, the dimension folder winning over {@code shaders/}. */
	private static Map<String, String> programFiles(PackSource source, String dimension) {
		Map<String, String> paths = new TreeMap<>();
		for (String file : source.list(PackPath.SHADERS)) {
			if (isProgramFile(file)) {
				paths.put(file, PackPath.SHADERS + "/" + file);
			}
		}
		String folder = PackPath.SHADERS + "/" + dimension;
		for (String file : source.list(folder)) {
			if (isProgramFile(file)) {
				paths.put(file, folder + "/" + file);
			}
		}
		return paths;
	}

	public String name() {
		return source.name();
	}

	/** The programs the pack provides, by name without extension ({@code composite}, {@code gbuffers_terrain}...). */
	public List<String> programs() {
		return programs;
	}

	/** The files of a program that exist, such as {@code [final.vsh, final.fsh]}, in vertex, fragment, geometry, compute order. */
	public List<String> filesOf(String program) {
		return PROGRAM_EXTENSIONS.stream().map(extension -> program + extension).filter(programPaths::containsKey).toList();
	}

	public List<ShaderOption> options() {
		return options;
	}

	/** Why parts of the pack cannot be used, one message each, or empty if all is well. */
	public List<String> problems() {
		return problems;
	}

	/** Raw access to the pack's files: textures, {@code block.properties} and so on. */
	public PackSource files() {
		return source;
	}

	/** The text of a program file such as {@code final.fsh}, with includes expanded and {@code values} applied. */
	public String source(String file, OptionValues values) {
		IncludeExpander expander = new IncludeExpander(source, text -> OptionApplier.apply(text, options, values));
		return expander.expand(programPaths.getOrDefault(file, PackPath.SHADERS + "/" + file));
	}

	/** {@code shaders.properties} read with the macros the options define; empty if the pack has none. */
	public ShaderProperties properties(OptionValues values) {
		return properties(values, Map.of());
	}

	/** Like {@link #properties(OptionValues)}, with more macros defined, such as the ones that describe the GL context. */
	public ShaderProperties properties(OptionValues values, Map<String, String> extraMacros) {
		String text = source.readText(PROPERTIES_FILE).orElse("");
		Map<String, String> minecraft = new HashMap<>(StandardMacros.minecraft(System.getProperty("os.name", "")));
		minecraft.putAll(extraMacros);
		return ShaderProperties.parse(text, minecraft, values.macros(options));
	}

	/** The ids {@code block.properties} gives the blocks, read with the same macros as {@link #properties}; none if the pack has no such file. */
	public BlockProperties blockProperties(OptionValues values, Map<String, String> extraMacros) {
		String text = source.readText(BLOCK_PROPERTIES_FILE).orElse("");
		Map<String, String> macros = new HashMap<>(StandardMacros.minecraft(System.getProperty("os.name", "")));
		macros.putAll(extraMacros);
		macros.putAll(values.macros(options));
		return BlockProperties.parse(text, macros);
	}

	public PackLang lang(String locale) {
		return PackLang.load(source, locale);
	}

	@Override
	public void close() {
		source.close();
	}

	private static boolean isProgramFile(String file) {
		return PROGRAM_EXTENSIONS.stream().anyMatch(file::endsWith);
	}
}
