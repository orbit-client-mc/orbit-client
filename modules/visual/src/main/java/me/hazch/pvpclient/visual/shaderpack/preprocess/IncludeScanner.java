package me.hazch.pvpclient.visual.shaderpack.preprocess;

import java.util.HashSet;
import java.util.Set;
import java.util.function.BiConsumer;
import me.hazch.pvpclient.visual.shaderpack.source.PackException;
import me.hazch.pvpclient.visual.shaderpack.source.PackSource;

/**
 * Visits the files of a pack's shaders without building their expanded text: each program and each file it includes,
 * once per scanner however many programs include it. Used to find a pack's options. The total text read is bounded,
 * so a zip full of huge files cannot make the scan run away.
 */
public final class IncludeScanner {

	/** How much text one scanner may read in all, in characters. */
	static final long MAX_CHARS = 16_000_000L;

	private final PackSource pack;
	private final long maxChars;
	private final Set<String> seen = new HashSet<>();
	/** The files being read right now, from the program down to the current include: finding one again is a loop. */
	private final Set<String> active = new HashSet<>();
	private long charsRead;

	public IncludeScanner(PackSource pack) {
		this(pack, MAX_CHARS);
	}

	IncludeScanner(PackSource pack, long maxChars) {
		this.pack = pack;
		this.maxChars = maxChars;
	}

	/** Whether the budget is spent: nothing more will be read, so there is no point in asking for more files. */
	public boolean isExhausted() {
		return charsRead >= maxChars;
	}

	/** Calls {@code visitor} with the path and raw text of {@code path} and of every file it includes, not yet visited. */
	public void scan(String path, BiConsumer<String, String> visitor) {
		visit(path, 0, visitor);
	}

	private void visit(String path, int depth, BiConsumer<String, String> visitor) {
		if (depth > IncludeExpander.MAX_DEPTH) {
			throw new PackException("Includes nested deeper than " + IncludeExpander.MAX_DEPTH + ": " + path);
		}
		if (active.contains(path)) {
			throw new PackException("A shader file includes itself: " + path);
		}
		if (!seen.add(path)) {
			return;
		}
		if (isExhausted()) {
			// Checked before reading: a file is inflated in full before its size is known.
			throw new PackException("The shaders are too large to scan: " + path);
		}
		String text = pack.readText(path).orElseThrow(() -> new PackException("Missing shader file " + path));
		charsRead += text.length();
		if (charsRead > maxChars) {
			throw new PackException("The shaders are too large to scan: " + path);
		}
		visitor.accept(path, text);
		active.add(path);
		try {
			scanIncludes(path, text, depth, visitor);
		} finally {
			active.remove(path);
		}
	}

	private void scanIncludes(String path, String text, int depth, BiConsumer<String, String> visitor) {
		boolean inBlockComment = false;
		int lineNumber = 0;
		for (String line : (Iterable<String>) text.lines()::iterator) {
			lineNumber++;
			if (!inBlockComment && IncludeExpander.isIncludeLine(line)) {
				visit(IncludeExpander.includedPath(pack, path, line, lineNumber), depth + 1, visitor);
			} else {
				inBlockComment = IncludeExpander.endsInsideBlockComment(line, inBlockComment);
			}
		}
	}
}
