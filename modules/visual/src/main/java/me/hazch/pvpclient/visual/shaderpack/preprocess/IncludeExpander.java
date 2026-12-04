package me.hazch.pvpclient.visual.shaderpack.preprocess;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import me.hazch.pvpclient.visual.shaderpack.source.PackException;
import me.hazch.pvpclient.visual.shaderpack.source.PackPath;
import me.hazch.pvpclient.visual.shaderpack.source.PackSource;

/**
 * Replaces each {@code #include "file"} of a shader by the text of that file, as OptiFine does before the driver
 * sees the source. A relative path starts at the including file's folder, a path with a leading slash at the
 * {@code shaders} folder. A {@code #include} inside a block comment is left alone.
 *
 * <p>Packs are untrusted, so one expansion is bounded in nesting depth, in the number of includes and in the size
 * of its output; a pack that exceeds them fails with a {@link PackException} instead of exhausting memory.
 */
public final class IncludeExpander {

	/** How deep includes may nest; the limit also stops a file that includes itself. */
	public static final int MAX_DEPTH = 10;

	/** How many {@code #include} lines one expansion may follow. */
	static final int MAX_INCLUDES = 2_000;

	/** How much text one expansion may produce, in characters. */
	static final int MAX_OUTPUT_CHARS = 2_000_000;

	private static final Pattern INCLUDE = Pattern.compile("^\\s*#\\s*include\\s+\"([^\"]+)\"\\s*(//.*)?$");
	private static final Pattern INCLUDE_START = Pattern.compile("^\\s*#\\s*include\\b");

	private final PackSource pack;
	private final UnaryOperator<String> transform;

	/** {@code transform} is applied to the text of every file as it is read, the main one and each include. */
	public IncludeExpander(PackSource pack, UnaryOperator<String> transform) {
		this.pack = pack;
		this.transform = transform;
	}

	/** The fully expanded text of the file at {@code path}. */
	public String expand(String path) {
		Run run = new Run();
		run.expand(path, 0);
		return run.out.toString();
	}

	/** The state of one expansion: the output so far and how much of each budget is used. */
	private final class Run {
		private final StringBuilder out = new StringBuilder();
		private final Map<String, String> texts = new HashMap<>();
		private int includes;

		private void expand(String path, int depth) {
			if (depth > MAX_DEPTH) {
				throw new PackException("Includes nested deeper than " + MAX_DEPTH + ": " + path);
			}
			boolean inBlockComment = false;
			int lineNumber = 0;
			for (String line : (Iterable<String>) text(path).lines()::iterator) {
				lineNumber++;
				if (!inBlockComment && isIncludeLine(line)) {
					if (++includes > MAX_INCLUDES) {
						throw new PackException("The shaders include too many files: " + path);
					}
					expand(includedPath(pack, path, line, lineNumber), depth + 1);
					continue;
				}
				inBlockComment = endsInsideBlockComment(line, inBlockComment);
				if (out.length() + line.length() + 1 > MAX_OUTPUT_CHARS) {
					throw new PackException("The shaders expand to too much text: " + path);
				}
				out.append(line).append('\n');
			}
		}

		/** A file's text after the transform, read once however often it is included. */
		private String text(String path) {
			String known = texts.get(path);
			if (known == null) {
				known = transform.apply(pack.readText(path).orElseThrow(() -> new PackException("Missing shader file " + path)));
				texts.put(path, known);
			}
			return known;
		}
	}

	static boolean isIncludeLine(String line) {
		return INCLUDE_START.matcher(line).find();
	}

	/** The pack path an {@code #include} line points to; throws a {@link PackException} naming the file and line if it cannot. */
	static String includedPath(PackSource pack, String includingFile, String line, int lineNumber) {
		String where = includingFile + " line " + lineNumber + ": ";
		Matcher matcher = INCLUDE.matcher(line);
		if (!matcher.matches()) {
			throw new PackException(where + "malformed #include, expected #include \"file\"");
		}
		String name = matcher.group(1);
		Optional<String> resolved = PackPath.resolveInclude(includingFile, name);
		if (resolved.isEmpty()) {
			throw new PackException(where + "#include \"" + name + "\" leaves the pack");
		}
		if (!pack.exists(resolved.get())) {
			throw new PackException(where + "cannot find " + resolved.get());
		}
		return resolved.get();
	}

	/** Whether a line that starts {@code inBlock} inside a block comment ends inside one too. */
	public static boolean endsInsideBlockComment(String line, boolean inBlock) {
		boolean inside = inBlock;
		int index = 0;
		// Where the next "//" is, looked for again only once the scan has gone past it (or never, when there is none left): a line of
		// thousands of "/* */" would otherwise search to its end for a "//" each time round, which is quadratic.
		int lineComment = line.indexOf("//");
		while (index < line.length()) {
			if (inside) {
				int end = line.indexOf("*/", index);
				if (end < 0) {
					return true;
				}
				inside = false;
				index = end + 2;
			} else {
				if (lineComment >= 0 && lineComment < index) {
					lineComment = line.indexOf("//", index);
				}
				int blockComment = line.indexOf("/*", index);
				if (blockComment < 0 || (lineComment >= 0 && lineComment < blockComment)) {
					return false;
				}
				inside = true;
				index = blockComment + 2;
			}
		}
		return inside;
	}
}
