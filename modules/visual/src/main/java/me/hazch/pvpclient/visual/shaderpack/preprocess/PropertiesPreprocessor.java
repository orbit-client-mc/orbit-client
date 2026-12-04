package me.hazch.pvpclient.visual.shaderpack.preprocess;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import me.hazch.pvpclient.visual.shaderpack.source.PackException;
import me.hazch.pvpclient.visual.shaderpack.source.PackText;

/**
 * Resolves the conditional directives of a properties file ({@code shaders.properties}, {@code block.properties}):
 * {@code #define #undef #ifdef #ifndef #if #elif #else #endif}. A directive is a {@code #} immediately followed by its
 * word and then a space, a parenthesis or the end of the line; any other line starting with {@code #} is a comment
 * (so {@code # if you enable this} is prose, not a condition). The result holds only the lines of the branches that
 * apply.
 */
public final class PropertiesPreprocessor {

	private static final Set<String> DIRECTIVES =
		Set.of("define", "undef", "ifdef", "ifndef", "if", "elif", "else", "endif");

	private PropertiesPreprocessor() {
	}

	/** Strict: a condition that cannot be evaluated throws {@link PackException}. */
	public static String process(String text, Map<String, String> macros) {
		return process(text, macros, null);
	}

	/**
	 * Like {@link #process(String, Map)}, but a condition that cannot be evaluated counts as false and is added to
	 * {@code problems} (when not null) instead of failing. Unbalanced directives still throw.
	 * {@code macros} is not changed; a {@code #define} in the file only affects the lines after it.
	 */
	public static String process(String text, Map<String, String> macros, List<String> problems) {
		Map<String, String> defined = new HashMap<>(macros);
		Deque<Branch> branches = new ArrayDeque<>();
		StringBuilder out = new StringBuilder();
		// One budget for the whole file: its conditions are cheap one by one and expensive in thousands.
		ConditionEvaluator.Budget budget = new ConditionEvaluator.Budget();
		int lineNumber = 0;
		for (String line : (Iterable<String>) text.lines()::iterator) {
			lineNumber++;
			String directive = directiveWord(line);
			if (directive == null) {
				if (!line.stripLeading().startsWith("#") && isActive(branches)) {
					out.append(line).append('\n');
				}
				continue;
			}
			String argument = line.stripLeading().substring(1 + directive.length()).strip();
			try {
				apply(directive, argument, defined, branches, new Conditions(problems, lineNumber, budget));
			} catch (IllegalArgumentException e) {
				throw new PackException("line " + lineNumber + ": " + e.getMessage(), e);
			}
		}
		if (!branches.isEmpty()) {
			throw new PackException("line " + lineNumber + ": missing #endif");
		}
		return out.toString();
	}

	/** The directive this line holds, or null if it is an ordinary line or a comment. */
	private static String directiveWord(String line) {
		String trimmed = line.stripLeading();
		if (!trimmed.startsWith("#")) {
			return null;
		}
		int end = 1;
		while (end < trimmed.length() && Character.isLetter(trimmed.charAt(end))) {
			end++;
		}
		String word = trimmed.substring(1, end);
		boolean wordEnds = end == trimmed.length() || Character.isWhitespace(trimmed.charAt(end)) || trimmed.charAt(end) == '(';
		return DIRECTIVES.contains(word) && wordEnds ? word : null;
	}

	/** Where a condition's problems go and what it may spend. */
	private record Conditions(List<String> problems, int lineNumber, ConditionEvaluator.Budget budget) {
	}

	private static void apply(String word, String argument, Map<String, String> defined, Deque<Branch> branches,
			Conditions conditions) {
		boolean parentActive = isActive(branches);
		switch (word) {
			case "define" -> {
				if (parentActive) {
					define(argument, defined);
				}
			}
			case "undef" -> {
				if (parentActive) {
					defined.remove(firstWord(argument));
				}
			}
			case "ifdef" -> branches.push(new Branch(parentActive, parentActive && defined.containsKey(firstWord(argument))));
			case "ifndef" -> branches.push(new Branch(parentActive, parentActive && !defined.containsKey(firstWord(argument))));
			case "if" -> branches.push(new Branch(parentActive, parentActive && condition(argument, defined, conditions)));
			case "elif" -> {
				Branch branch = requireBranch(branches, "#elif");
				boolean parent = branch.parentActive;
				branch.elseIf(parent, parent && !branch.taken && condition(argument, defined, conditions));
			}
			case "else" -> {
				Branch branch = requireBranch(branches, "#else");
				branch.otherwise(branch.parentActive);
			}
			case "endif" -> {
				requireBranch(branches, "#endif");
				branches.pop();
			}
			default -> throw new IllegalArgumentException("Unknown directive #" + word);
		}
	}

	private static boolean condition(String argument, Map<String, String> defined, Conditions conditions) {
		List<String> problems = conditions.problems();
		if (problems != null && conditions.budget().isExhausted()) {
			// Already reported once, when the budget ran out; the rest of the file's conditions are off without more noise.
			return false;
		}
		try {
			return ConditionEvaluator.evaluate(argument, defined, conditions.budget());
		} catch (IllegalArgumentException e) {
			if (problems == null) {
				throw e;
			}
			PackText.addProblem(problems, "line " + conditions.lineNumber() + ": " + e.getMessage());
			return false;
		}
	}

	private static void define(String argument, Map<String, String> defined) {
		String name = firstWord(argument);
		if (name.isEmpty()) {
			throw new IllegalArgumentException("#define needs a name");
		}
		String value = argument.substring(name.length());
		int comment = value.indexOf("//");
		defined.put(name, (comment >= 0 ? value.substring(0, comment) : value).strip());
	}

	private static String firstWord(String text) {
		int end = 0;
		while (end < text.length() && (Character.isLetterOrDigit(text.charAt(end)) || text.charAt(end) == '_')) {
			end++;
		}
		return text.substring(0, end);
	}

	private static boolean isActive(Deque<Branch> branches) {
		return branches.isEmpty() || branches.peek().active;
	}

	private static Branch requireBranch(Deque<Branch> branches, String directive) {
		Branch branch = branches.peek();
		if (branch == null) {
			throw new IllegalArgumentException(directive + " without #if");
		}
		return branch;
	}

	/** One {@code #if ... #endif}: which of its parts is being read. */
	private static final class Branch {
		private final boolean parentActive;
		private boolean active;
		private boolean taken;
		private boolean sawElse;

		private Branch(boolean parentActive, boolean active) {
			this.parentActive = parentActive;
			this.active = active;
			this.taken = active;
		}

		private void elseIf(boolean parent, boolean condition) {
			if (sawElse) {
				throw new IllegalArgumentException("#elif after #else");
			}
			active = parent && condition;
			taken |= active;
		}

		private void otherwise(boolean parent) {
			if (sawElse) {
				throw new IllegalArgumentException("Second #else");
			}
			sawElse = true;
			active = parent && !taken;
			taken = true;
		}
	}
}
