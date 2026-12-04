package me.hazch.pvpclient.visual.shaderpack.preprocess;

import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * Evaluates the expression of a {@code #if}: integers, macro names, {@code defined}, {@code ! - + ~}, {@code * / %},
 * {@code + -}, comparisons, {@code == !=}, {@code &&} and {@code ||}. A name that is not a macro is 0, a macro with
 * no value is 1, and a macro's value may itself be an expression.
 *
 * <p>Expressions come from downloaded packs, so the work is bounded: a length limit, a nesting limit, a step budget
 * for each expression, a {@link Budget} for all the expressions of one file, and every macro is evaluated at most
 * once per expression.
 */
public final class ConditionEvaluator {

	/** Said when a file's {@link Budget} runs out. */
	public static final String BUDGET_MESSAGE = "This file has too many conditions to read; the rest count as off";

	private static final int MAX_MACRO_DEPTH = 16;
	private static final int MAX_NESTING = 64;
	private static final int MAX_LENGTH = 4096;
	private static final int MAX_STEPS = 100_000;

	/**
	 * The work all the conditions of one file may take together: every expression costs its length and one for each
	 * step of evaluating it. Without it a file of many small conditions, each within its own limits, could take minutes.
	 */
	public static final class Budget {

		private static final long DEFAULT_STEPS = 1_000_000L;

		private long remaining;

		public Budget() {
			this(DEFAULT_STEPS);
		}

		Budget(long steps) {
			this.remaining = steps;
		}

		/** Whether nothing is left, so that the next expression is not even tried. */
		public boolean isExhausted() {
			return remaining <= 0;
		}

		private void spend(long amount) {
			remaining -= amount;
			if (remaining < 0) {
				throw new IllegalArgumentException(BUDGET_MESSAGE);
			}
		}
	}

	private final String text;
	private final Context context;
	private final int depth;
	private int pos;

	private ConditionEvaluator(String text, Context context, int depth) {
		this.text = text;
		this.context = context;
		this.depth = depth;
	}

	/** What one {@link #evaluate} call shares between the expression and the macros it expands. */
	private static final class Context {
		private final Map<String, String> macros;
		private final Map<String, Long> known = new HashMap<>();
		private final Budget budget;
		/** Nesting of the evaluation in progress, macros included: this is what the call stack is made of. */
		private int nesting;
		private int steps;

		private Context(Map<String, String> macros, Budget budget) {
			this.macros = macros;
			this.budget = budget;
		}

		private void step() {
			budget.spend(1);
			if (++steps > MAX_STEPS) {
				throw new IllegalArgumentException("The expression is too complex");
			}
		}
	}

	/** Whether the expression is not zero. Throws {@link IllegalArgumentException} if it cannot be parsed. */
	public static boolean evaluate(String expression, Map<String, String> macros) {
		return evaluate(expression, macros, new Budget());
	}

	/** Like {@link #evaluate(String, Map)}, charging the work to {@code budget}, which the conditions of a file share. */
	public static boolean evaluate(String expression, Map<String, String> macros, Budget budget) {
		return value(expression, new Context(macros, budget), 0) != 0;
	}

	private static long value(String expression, Context context, int depth) {
		if (depth > MAX_MACRO_DEPTH) {
			throw new IllegalArgumentException("Macros refer to each other in a loop: " + expression);
		}
		if (expression.length() > MAX_LENGTH) {
			throw new IllegalArgumentException("The expression is too long");
		}
		context.budget.spend(1L + expression.length());
		String body = withoutBlockComments(expression);
		int comment = body.indexOf("//");
		if (comment >= 0) {
			body = body.substring(0, comment);
		}
		ConditionEvaluator parser = new ConditionEvaluator(body, context, depth);
		long result = parser.or();
		parser.skipSpaces();
		if (parser.pos != body.length()) {
			throw new IllegalArgumentException("Unexpected '" + body.charAt(parser.pos) + "' in: " + expression);
		}
		return result;
	}

	/**
	 * The text with each block comment replaced by a space; one that is never closed stays as it is. One pass: a regex
	 * for this takes quadratic time on many comment openers with no end, which a pack can put in every line.
	 */
	private static String withoutBlockComments(String text) {
		int open = text.indexOf("/*");
		if (open < 0) {
			return text;
		}
		StringBuilder out = new StringBuilder(text.length());
		int from = 0;
		while (open >= 0) {
			int close = text.indexOf("*/", open + 2);
			if (close < 0) {
				break;
			}
			out.append(text, from, open).append(' ');
			from = close + 2;
			open = text.indexOf("/*", from);
		}
		return out.append(text, from, text.length()).toString();
	}

	private long or() {
		long left = and();
		while (accept("||")) {
			long right = and();
			left = left != 0 || right != 0 ? 1 : 0;
		}
		return left;
	}

	private long and() {
		long left = equality();
		while (accept("&&")) {
			long right = equality();
			left = left != 0 && right != 0 ? 1 : 0;
		}
		return left;
	}

	private long equality() {
		long left = relational();
		while (true) {
			if (accept("==")) {
				left = left == relational() ? 1 : 0;
			} else if (accept("!=")) {
				left = left != relational() ? 1 : 0;
			} else {
				return left;
			}
		}
	}

	private long relational() {
		long left = additive();
		while (true) {
			if (accept("<=")) {
				left = left <= additive() ? 1 : 0;
			} else if (accept(">=")) {
				left = left >= additive() ? 1 : 0;
			} else if (accept("<")) {
				left = left < additive() ? 1 : 0;
			} else if (accept(">")) {
				left = left > additive() ? 1 : 0;
			} else {
				return left;
			}
		}
	}

	private long additive() {
		long left = multiplicative();
		while (true) {
			if (accept("+")) {
				left += multiplicative();
			} else if (accept("-")) {
				left -= multiplicative();
			} else {
				return left;
			}
		}
	}

	private long multiplicative() {
		long left = unary();
		while (true) {
			if (accept("*")) {
				left *= unary();
			} else if (accept("/")) {
				left /= nonZero(unary());
			} else if (accept("%")) {
				left %= nonZero(unary());
			} else {
				return left;
			}
		}
	}

	private long unary() {
		if (accept("!")) {
			return nested(() -> unary() == 0 ? 1 : 0);
		}
		if (accept("-")) {
			return nested(() -> -unary());
		}
		if (accept("+")) {
			return nested(this::unary);
		}
		if (accept("~")) {
			return nested(() -> ~unary());
		}
		return primary();
	}

	private long primary() {
		context.step();
		skipSpaces();
		if (pos >= text.length()) {
			throw new IllegalArgumentException("The expression ends too soon: " + text);
		}
		if (accept("(")) {
			long inner = nested(this::or);
			if (!accept(")")) {
				throw new IllegalArgumentException("Missing ')' in: " + text);
			}
			return inner;
		}
		char c = text.charAt(pos);
		if (Character.isDigit(c)) {
			return number();
		}
		if (isIdentifierStart(c)) {
			return identifier();
		}
		throw new IllegalArgumentException("Unexpected '" + c + "' in: " + text);
	}

	/** Runs a sub-expression one level deeper; deeply nested input stops here instead of overflowing the stack. */
	private long nested(LongSupplier inner) {
		if (++context.nesting > MAX_NESTING) {
			throw new IllegalArgumentException("The expression nests too deeply");
		}
		try {
			return inner.getAsLong();
		} finally {
			context.nesting--;
		}
	}

	private long number() {
		int start = pos;
		boolean hex = text.startsWith("0x", pos) || text.startsWith("0X", pos);
		pos += hex ? 2 : 0;
		int digitsStart = pos;
		while (pos < text.length() && Character.digit(text.charAt(pos), hex ? 16 : 10) >= 0) {
			pos++;
		}
		String digits = text.substring(digitsStart, pos);
		while (pos < text.length() && "uUlL".indexOf(text.charAt(pos)) >= 0) {
			pos++;
		}
		try {
			return Long.parseLong(digits, hex ? 16 : 10);
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException("Bad number '" + text.substring(start, pos) + "' in: " + text, e);
		}
	}

	private long identifier() {
		String name = readIdentifier();
		if (name.equals("defined")) {
			boolean parenthesis = accept("(");
			skipSpaces();
			if (pos >= text.length() || !isIdentifierStart(text.charAt(pos))) {
				throw new IllegalArgumentException("'defined' needs a name in: " + text);
			}
			String target = readIdentifier();
			if (parenthesis && !accept(")")) {
				throw new IllegalArgumentException("Missing ')' after defined(" + target + " in: " + text);
			}
			return context.macros.containsKey(target) ? 1 : 0;
		}
		return macroValue(name);
	}

	/** A macro's value, evaluated once however often it is referenced. */
	private long macroValue(String name) {
		String body = context.macros.get(name);
		if (body == null) {
			return 0;
		}
		if (body.isBlank()) {
			return 1;
		}
		Long known = context.known.get(name);
		if (known != null) {
			return known;
		}
		long result = value(body, context, depth + 1);
		context.known.put(name, result);
		return result;
	}

	private String readIdentifier() {
		int start = pos;
		while (pos < text.length() && isIdentifierPart(text.charAt(pos))) {
			pos++;
		}
		return text.substring(start, pos);
	}

	private boolean accept(String token) {
		skipSpaces();
		if (text.startsWith(token, pos)) {
			pos += token.length();
			return true;
		}
		return false;
	}

	private void skipSpaces() {
		while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) {
			pos++;
		}
	}

	private static long nonZero(long divisor) {
		if (divisor == 0) {
			throw new IllegalArgumentException("Division by zero");
		}
		return divisor;
	}

	private static boolean isIdentifierStart(char c) {
		return Character.isLetter(c) || c == '_';
	}

	private static boolean isIdentifierPart(char c) {
		return Character.isLetterOrDigit(c) || c == '_';
	}
}
