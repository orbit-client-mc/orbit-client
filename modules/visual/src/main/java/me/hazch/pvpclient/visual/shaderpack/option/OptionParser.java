package me.hazch.pvpclient.visual.shaderpack.option;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import me.hazch.pvpclient.visual.shaderpack.option.ShaderOption.Form;
import me.hazch.pvpclient.visual.shaderpack.option.ShaderOption.Kind;

/**
 * Finds the options in a shader source the way OptiFine does:
 * <ul>
 * <li>{@code #define NAME} is a switch, but only if the pack tests it with {@code #ifdef}, {@code #ifndef} or
 * {@code defined}, in this file or in another of the pack's files. A {@code //} in front of the define means it is
 * off by default.</li>
 * <li>{@code #define NAME value // [a b c]} is a value picked from the list. Without a list it is not an option.</li>
 * <li>{@code const int NAME = value; // [a b c]} is an option for the names OptiFine knows ({@link #KNOWN_CONSTS}).</li>
 * </ul>
 * If a name is declared twice with different defaults, in one file or in several, it is marked as conflicting.
 *
 * <p>Sources are untrusted, so lines longer than {@link #MAX_LINE_LENGTH} are not examined.
 */
public final class OptionParser {

	/** Longer lines (minified code, padding) are skipped; no real declaration comes close. */
	static final int MAX_LINE_LENGTH = 2000;

	/** The {@code const} declarations of the shader format that a pack may expose as options. */
	static final Set<String> KNOWN_CONSTS = Set.of(
		"shadowMapResolution", "shadowMapFov", "shadowDistance", "shadowDistanceRenderMul", "shadowIntervalSize",
		"generateShadowMipmap", "generateShadowColorMipmap", "shadowHardwareFiltering", "shadowHardwareFiltering0",
		"shadowHardwareFiltering1", "shadowtex0Mipmap", "shadowtexMipmap", "shadowtex1Mipmap", "shadowcolor0Mipmap",
		"shadowColor0Mipmap", "shadowcolor1Mipmap", "shadowColor1Mipmap", "shadowtex0Nearest", "shadowtexNearest",
		"shadow0MinMagNearest", "shadowtex1Nearest", "shadow1MinMagNearest", "shadowcolor0Nearest",
		"shadowColor0Nearest", "shadowColor0MinMagNearest", "shadowcolor1Nearest", "shadowColor1Nearest",
		"shadowColor1MinMagNearest", "wetnessHalflife", "drynessHalflife", "eyeBrightnessHalflife",
		"centerDepthHalflife", "sunPathRotation", "ambientOcclusionLevel", "superSamplingLevel",
		"noiseTextureResolution");

	/**
	 * {@code [//] #define NAME [value] [// comment]}; the groups let {@link OptionApplier} rebuild the line.
	 * {@code UNIX_LINES} so that only a real newline ends a line, not the other Unicode separators.
	 */
	static final Pattern DEFINE = Pattern.compile(
		"^(?<indent>\\s*)(?<off>//\\s*)?(?<directive>#\\s*define\\s+)(?<name>[A-Za-z_]\\w*)"
			+ "(?:\\s+(?!//)(?<value>\\S+))?(?<rest>\\s*(?://.*)?)$", Pattern.UNIX_LINES);

	/** {@code const int|float|bool NAME = value; [// comment]}; the value still has any trailing spaces. */
	static final Pattern CONST = Pattern.compile(
		"^(?<indent>\\s*)const\\s+(?<type>int|float|bool)\\s+(?<name>\\w+)\\s*=\\s*+(?<value>[^;]+);(?<rest>.*)$",
		Pattern.UNIX_LINES);

	private static final Pattern IF_DEFINED =
		Pattern.compile("#\\s*if(?:n)?def\\s+(\\w+)|\\bdefined\\s*+\\(?+\\s*+(\\w+)", Pattern.UNIX_LINES);

	private OptionParser() {
	}

	/** The options declared in one file, judging switches by the tests found in that file alone. */
	public static List<ShaderOption> parse(String text) {
		return parse(text, namesTested(text));
	}

	/**
	 * The options declared in one file, in order. A {@code #define} without a value counts as a switch if its name is in
	 * {@code tested}, which may come from the whole pack (see {@link #namesTested}).
	 */
	public static List<ShaderOption> parse(String text, Set<String> tested) {
		Map<String, ShaderOption> found = new LinkedHashMap<>();
		for (String line : (Iterable<String>) text.lines()::iterator) {
			if (line.length() <= MAX_LINE_LENGTH) {
				parseLine(line, tested).ifPresent(option -> accumulate(found, option));
			}
		}
		return new ArrayList<>(found.values());
	}

	/** The names that {@code text} tests with {@code #ifdef}, {@code #ifndef} or {@code defined}. */
	public static Set<String> namesTested(String text) {
		Set<String> names = new HashSet<>();
		for (String line : (Iterable<String>) text.lines()::iterator) {
			if (line.length() > MAX_LINE_LENGTH) {
				continue;
			}
			Matcher matcher = IF_DEFINED.matcher(line);
			while (matcher.find()) {
				names.add(matcher.group(1) != null ? matcher.group(1) : matcher.group(2));
			}
		}
		return names;
	}

	/**
	 * Combines the options of several files. The first declaration wins; if another gives the same name a different
	 * default the option is marked as conflicting.
	 */
	public static List<ShaderOption> merge(Collection<List<ShaderOption>> perFile) {
		Map<String, ShaderOption> merged = new LinkedHashMap<>();
		perFile.forEach(options -> options.forEach(option -> accumulate(merged, option)));
		return new ArrayList<>(merged.values());
	}

	private static void accumulate(Map<String, ShaderOption> options, ShaderOption option) {
		ShaderOption known = options.get(option.name());
		if (known == null) {
			options.put(option.name(), option);
		} else if (!known.defaultValue().equals(option.defaultValue()) || known.kind() != option.kind()) {
			options.put(option.name(), known.asConflicting());
		}
	}

	private static Optional<ShaderOption> parseLine(String line, Set<String> tested) {
		Matcher define = DEFINE.matcher(line);
		if (define.matches()) {
			return defineOption(define, tested);
		}
		Matcher constant = CONST.matcher(line);
		if (constant.matches() && KNOWN_CONSTS.contains(constant.group("name"))) {
			return Optional.of(constOption(constant));
		}
		return Optional.empty();
	}

	private static Optional<ShaderOption> defineOption(Matcher define, Set<String> tested) {
		String name = define.group("name");
		String value = define.group("value");
		boolean off = define.group("off") != null;
		Comment comment = Comment.of(define.group("rest"));
		if (value == null) {
			if (!tested.contains(name)) {
				return Optional.empty();
			}
			return Optional.of(new ShaderOption(name, Kind.SWITCH, Form.DEFINE, String.valueOf(!off),
				List.of("true", "false"), comment.text, false));
		}
		if (off || comment.values.isEmpty()) {
			return Optional.empty();
		}
		return Optional.of(new ShaderOption(name, Kind.VALUE, Form.DEFINE, value,
			withDefault(value, comment.values), comment.text, false));
	}

	private static ShaderOption constOption(Matcher constant) {
		String value = constant.group("value").strip();
		Comment comment = Comment.of(constant.group("rest"));
		List<String> values = comment.values.isEmpty() ? List.of() : withDefault(value, comment.values);
		return new ShaderOption(constant.group("name"), Kind.VALUE, Form.CONST, value, values, comment.text, false);
	}

	private static List<String> withDefault(String value, List<String> values) {
		if (values.contains(value)) {
			return values;
		}
		List<String> all = new ArrayList<>();
		all.add(value);
		all.addAll(values);
		return all;
	}

	/** The text after {@code //} on a line: a tooltip and, in brackets, the allowed values. */
	private record Comment(String text, List<String> values) {

		static Comment of(String rest) {
			String comment = rest.strip();
			if (!comment.startsWith("//")) {
				return new Comment("", List.of());
			}
			comment = comment.substring(2).strip();
			// From the first '[' to the first ']' after it. Found with indexOf and not a regex: the line is a downloaded pack's, and a
			// pattern that may skip over '[' inside the brackets takes quadratic time on a comment made of them.
			int open = comment.indexOf('[');
			int close = open < 0 ? -1 : comment.indexOf(']', open + 1);
			if (close < 0) {
				return new Comment(comment, List.of());
			}
			String text = (comment.substring(0, open) + comment.substring(close + 1)).strip();
			String inside = comment.substring(open + 1, close).strip();
			return new Comment(text, inside.isEmpty() ? List.of() : List.of(inside.split("\\s+")));
		}
	}
}
