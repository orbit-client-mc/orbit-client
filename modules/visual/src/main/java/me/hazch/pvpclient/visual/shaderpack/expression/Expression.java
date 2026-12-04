package me.hazch.pvpclient.visual.shaderpack.expression;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.function.IntSupplier;
import java.util.function.Predicate;

/**
 * The expressions of {@code uniform.float.name = ...} and {@code variable.float.name = ...} lines in {@code shaders.properties}:
 * numbers, names of values, {@code + - * / %}, comparisons, {@code && || !} and the functions of the format ({@code if},
 * {@code smooth}, {@code fmod}, {@code in}, {@code min}...). Every value is a number; a comparison or a logical operator gives 1 or
 * 0, and anything that is not 0 counts as true.
 *
 * <p>Read once, so everything that can be wrong with the text (an unknown name, a wrong number of arguments) is found when it is
 * parsed. Evaluating never fails: a result that is not a finite number is 0.
 */
public final class Expression {

	/** What an expression is evaluated against. */
	public interface Context {

		/** The value of a name the expression was allowed to use. */
		double variable(String name);

		/**
		 * The value kept under {@code id}, moved toward {@code value}: with the half-life {@code up} (seconds) while it rises and
		 * {@code down} while it falls. Called every time the expression is evaluated.
		 */
		double smooth(int id, double value, double up, double down);
	}

	/** The text is not an expression this renderer can use. The message says what is wrong with it. */
	public static final class ParseException extends RuntimeException {

		private static final long serialVersionUID = 1L;

		ParseException(String message) {
			super(message);
		}
	}

	private static final int MAX_CHARS = 2_000;
	private static final int MAX_DEPTH = 48;
	private static final int MAX_NODES = 2_000;

	private interface Node {
		double eval(Context context);
	}

	/** A number written in the text. The id of a {@code smooth} has to be one, so it is known when the text is read. */
	private record Constant(double value) implements Node {

		@Override
		public double eval(Context context) {
			return value;
		}
	}

	private final Node root;

	private Expression(Node root) {
		this.root = root;
	}

	/**
	 * @param isVariable which names the expression may read besides the constants it knows ({@code pi}, {@code true}, biomes)
	 * @throws ParseException when the text cannot be used
	 */
	public static Expression parse(String text, Predicate<String> isVariable) {
		if (text.length() > MAX_CHARS) {
			throw new ParseException("The expression is longer than " + MAX_CHARS + " characters");
		}
		Parser parser = new Parser(text, isVariable);
		Node root = parser.expression(0);
		parser.expectEnd();
		return new Expression(root);
	}

	public double eval(Context context) {
		return finite(root.eval(context));
	}

	private static double finite(double value) {
		return Double.isNaN(value) || Double.isInfinite(value) ? 0.0 : value;
	}

	private static double bool(boolean value) {
		return value ? 1.0 : 0.0;
	}

	private static final class Parser {

		private final String text;
		private final Predicate<String> isVariable;
		private int position;
		private int nodes;
		/** How many {@code smooth} calls had no id of their own; they are numbered -1, -2... so they cannot meet a written one. */
		private int unnamedSmooths;

		Parser(String text, Predicate<String> isVariable) {
			this.text = text;
			this.isVariable = isVariable;
		}

		void expectEnd() {
			skipSpaces();
			if (position < text.length()) {
				throw new ParseException("Unexpected '" + text.charAt(position) + "' at " + position);
			}
		}

		Node expression(int depth) {
			return or(depth + 1);
		}

		private Node or(int depth) {
			Node left = and(depth);
			while (accept("||")) {
				Node a = left;
				Node b = and(depth);
				left = node(context -> bool(a.eval(context) != 0.0 || b.eval(context) != 0.0));
			}
			return left;
		}

		private Node and(int depth) {
			Node left = equality(depth);
			while (accept("&&")) {
				Node a = left;
				Node b = equality(depth);
				left = node(context -> bool(a.eval(context) != 0.0 && b.eval(context) != 0.0));
			}
			return left;
		}

		private Node equality(int depth) {
			Node left = comparison(depth);
			while (true) {
				if (accept("==")) {
					Node a = left;
					Node b = comparison(depth);
					left = node(context -> bool(a.eval(context) == b.eval(context)));
				} else if (accept("!=")) {
					Node a = left;
					Node b = comparison(depth);
					left = node(context -> bool(a.eval(context) != b.eval(context)));
				} else {
					return left;
				}
			}
		}

		private Node comparison(int depth) {
			Node left = sum(depth);
			while (true) {
				Node a = left;
				if (accept("<=")) {
					Node b = sum(depth);
					left = node(context -> bool(a.eval(context) <= b.eval(context)));
				} else if (accept(">=")) {
					Node b = sum(depth);
					left = node(context -> bool(a.eval(context) >= b.eval(context)));
				} else if (acceptSingle('<')) {
					Node b = sum(depth);
					left = node(context -> bool(a.eval(context) < b.eval(context)));
				} else if (acceptSingle('>')) {
					Node b = sum(depth);
					left = node(context -> bool(a.eval(context) > b.eval(context)));
				} else {
					return left;
				}
			}
		}

		private Node sum(int depth) {
			Node left = product(depth);
			while (true) {
				Node a = left;
				if (acceptSingle('+')) {
					Node b = product(depth);
					left = node(context -> a.eval(context) + b.eval(context));
				} else if (acceptSingle('-')) {
					Node b = product(depth);
					left = node(context -> a.eval(context) - b.eval(context));
				} else {
					return left;
				}
			}
		}

		private Node product(int depth) {
			Node left = unary(depth);
			while (true) {
				Node a = left;
				if (acceptSingle('*')) {
					Node b = unary(depth);
					left = node(context -> a.eval(context) * b.eval(context));
				} else if (acceptSingle('/')) {
					Node b = unary(depth);
					left = node(context -> divide(a.eval(context), b.eval(context)));
				} else if (acceptSingle('%')) {
					Node b = unary(depth);
					left = node(context -> remainder(a.eval(context), b.eval(context)));
				} else {
					return left;
				}
			}
		}

		private Node unary(int depth) {
			checkDepth(depth);
			if (acceptSingle('-')) {
				Node operand = unary(depth + 1);
				return node(context -> -operand.eval(context));
			}
			if (acceptSingle('+')) {
				return unary(depth + 1);
			}
			if (acceptSingle('!')) {
				Node operand = unary(depth + 1);
				return node(context -> bool(operand.eval(context) == 0.0));
			}
			return primary(depth);
		}

		private Node primary(int depth) {
			skipSpaces();
			if (position >= text.length()) {
				throw new ParseException("The expression ends too soon");
			}
			char c = text.charAt(position);
			if (c == '(') {
				position++;
				Node inner = expression(depth);
				if (!acceptSingle(')')) {
					throw new ParseException("Missing ')' at " + position);
				}
				return inner;
			}
			if (Character.isDigit(c) || c == '.') {
				return number();
			}
			if (Character.isLetter(c) || c == '_') {
				return nameOrCall(depth);
			}
			throw new ParseException("Unexpected '" + c + "' at " + position);
		}

		private Node number() {
			int start = position;
			while (position < text.length() && (Character.isDigit(text.charAt(position)) || text.charAt(position) == '.')) {
				position++;
			}
			if (position < text.length() && (text.charAt(position) == 'e' || text.charAt(position) == 'E')) {
				int mark = position;
				position++;
				if (position < text.length() && (text.charAt(position) == '+' || text.charAt(position) == '-')) {
					position++;
				}
				int digits = position;
				while (position < text.length() && Character.isDigit(text.charAt(position))) {
					position++;
				}
				if (digits == position) {
					position = mark;
				}
			}
			String literal = text.substring(start, position);
			if (position < text.length() && (text.charAt(position) == 'f' || text.charAt(position) == 'F')) {
				position++;
			}
			double value;
			try {
				value = Double.parseDouble(literal);
			} catch (NumberFormatException e) {
				throw new ParseException("'" + literal + "' is not a number");
			}
			return node(new Constant(value));
		}

		private Node nameOrCall(int depth) {
			int start = position;
			while (position < text.length() && isNameCharacter()) {
				position++;
			}
			String name = text.substring(start, position);
			skipSpaces();
			if (position < text.length() && text.charAt(position) == '(') {
				position++;
				List<Node> arguments = arguments(depth);
				return Functions.call(name, arguments, this::node, () -> -(++unnamedSmooths));
			}
			return constantOrVariable(name);
		}

		/**
		 * Letters, digits and underscores, and a dot followed by a letter or a digit: {@code cameraPosition.y} and the element of a
		 * matrix, {@code gbufferProjection.1.1}, are one name each.
		 */
		private boolean isNameCharacter() {
			char c = text.charAt(position);
			if (c == '.') {
				return position + 1 < text.length() && Character.isLetterOrDigit(text.charAt(position + 1));
			}
			return Character.isLetterOrDigit(c) || c == '_';
		}

		private List<Node> arguments(int depth) {
			List<Node> arguments = new ArrayList<>();
			skipSpaces();
			if (acceptSingle(')')) {
				return arguments;
			}
			do {
				arguments.add(expression(depth));
			} while (acceptSingle(','));
			if (!acceptSingle(')')) {
				throw new ParseException("Missing ')' at " + position);
			}
			return arguments;
		}

		private Node constantOrVariable(String name) {
			switch (name) {
				case "true" -> {
					return node(context -> 1.0);
				}
				case "false" -> {
					return node(context -> 0.0);
				}
				case "pi" -> {
					return node(context -> Math.PI);
				}
				default -> {
				}
			}
			if (isVariable.test(name)) {
				return node(context -> context.variable(name));
			}
			if (Biomes.isBiomeName(name)) {
				// A biome this version does not have: a number nothing equals, so a test for it is simply false.
				OptionalInt id = Biomes.idOf(name);
				double value = id.isPresent() ? id.getAsInt() : -1.0;
				return node(context -> value);
			}
			throw new ParseException("'" + name + "' is not a value this renderer knows");
		}

		private Node node(Node node) {
			if (++nodes > MAX_NODES) {
				throw new ParseException("The expression is too long");
			}
			return node;
		}

		private void checkDepth(int depth) {
			if (depth > MAX_DEPTH) {
				throw new ParseException("The expression is nested more than " + MAX_DEPTH + " deep");
			}
		}

		private boolean accept(String token) {
			skipSpaces();
			if (text.startsWith(token, position)) {
				position += token.length();
				return true;
			}
			return false;
		}

		/** One character that is not the first of a two-character operator ({@code <} but not {@code <=}, {@code !} but not {@code !=}). */
		private boolean acceptSingle(char c) {
			skipSpaces();
			if (position >= text.length() || text.charAt(position) != c) {
				return false;
			}
			char next = position + 1 < text.length() ? text.charAt(position + 1) : '\0';
			boolean twoCharacterOperator = switch (c) {
				case '<', '>', '!' -> next == '=';
				case '&' -> next == '&';
				case '|' -> next == '|';
				default -> false;
			};
			if (twoCharacterOperator) {
				return false;
			}
			position++;
			return true;
		}

		private void skipSpaces() {
			while (position < text.length() && Character.isWhitespace(text.charAt(position))) {
				position++;
			}
		}
	}

	private static double remainder(double a, double b) {
		return b == 0.0 ? 0.0 : a % b;
	}

	private static double divide(double a, double b) {
		return b == 0.0 ? 0.0 : a / b;
	}

	private static final class Functions {

		private Functions() {
		}

		static Node call(String name, List<Node> args, java.util.function.UnaryOperator<Node> register, IntSupplier implicitId) {
			Node node = switch (name) {
				case "sin" -> unary(name, args, Math::sin);
				case "cos" -> unary(name, args, Math::cos);
				case "tan" -> unary(name, args, Math::tan);
				case "asin" -> unary(name, args, Math::asin);
				case "acos" -> unary(name, args, Math::acos);
				case "atan" -> unary(name, args, Math::atan);
				case "sqrt" -> unary(name, args, Math::sqrt);
				case "exp" -> unary(name, args, Math::exp);
				case "log" -> unary(name, args, Math::log);
				case "log10" -> unary(name, args, Math::log10);
				case "abs" -> unary(name, args, Math::abs);
				case "floor" -> unary(name, args, Math::floor);
				case "ceil" -> unary(name, args, Math::ceil);
				case "round" -> unary(name, args, value -> Math.floor(value + 0.5));
				case "frac" -> unary(name, args, value -> value - Math.floor(value));
				case "signum" -> unary(name, args, Math::signum);
				case "torad" -> unary(name, args, Math::toRadians);
				case "todeg" -> unary(name, args, Math::toDegrees);
				case "atan2" -> binary(name, args, Math::atan2);
				case "pow" -> binary(name, args, Math::pow);
				case "fmod" -> binary(name, args, (a, b) -> b == 0.0 ? 0.0 : a - b * Math.floor(a / b));
				case "min" -> variadic(name, args, Math::min);
				case "max" -> variadic(name, args, Math::max);
				case "clamp" -> clamp(args);
				case "equals" -> equals(args);
				case "random" -> random(args);
				case "if" -> choose(args);
				case "in" -> in(args);
				case "smooth" -> smooth(args, implicitId);
				default -> throw new ParseException("'" + name + "' is not a function this renderer knows");
			};
			return register.apply(node);
		}

		private static void arity(String name, List<Node> args, int min, int max) {
			if (args.size() < min || args.size() > max) {
				String expected = min == max ? String.valueOf(min) : max == Integer.MAX_VALUE ? "at least " + min : min + " to " + max;
				throw new ParseException(name + " takes " + expected + " arguments, not " + args.size());
			}
		}

		private static Node unary(String name, List<Node> args, java.util.function.DoubleUnaryOperator function) {
			arity(name, args, 1, 1);
			Node a = args.get(0);
			return context -> function.applyAsDouble(a.eval(context));
		}

		private static Node binary(String name, List<Node> args, java.util.function.DoubleBinaryOperator function) {
			arity(name, args, 2, 2);
			Node a = args.get(0);
			Node b = args.get(1);
			return context -> function.applyAsDouble(a.eval(context), b.eval(context));
		}

		private static Node variadic(String name, List<Node> args, java.util.function.DoubleBinaryOperator function) {
			arity(name, args, 2, Integer.MAX_VALUE);
			return context -> {
				double result = args.get(0).eval(context);
				for (int i = 1; i < args.size(); i++) {
					result = function.applyAsDouble(result, args.get(i).eval(context));
				}
				return result;
			};
		}

		private static Node clamp(List<Node> args) {
			arity("clamp", args, 3, 3);
			return context -> Math.min(Math.max(args.get(0).eval(context), args.get(1).eval(context)), args.get(2).eval(context));
		}

		private static Node equals(List<Node> args) {
			arity("equals", args, 3, 3);
			return context -> bool(Math.abs(args.get(0).eval(context) - args.get(1).eval(context)) <= args.get(2).eval(context));
		}

		private static Node random(List<Node> args) {
			arity("random", args, 0, 0);
			return context -> Math.random();
		}

		/** {@code if(condition, value, condition, value, ..., otherwise)}: the value of the first condition that holds. */
		private static Node choose(List<Node> args) {
			if (args.size() < 3 || args.size() % 2 == 0) {
				throw new ParseException("if takes pairs of a condition and a value, then a last value, not " + args.size() + " arguments");
			}
			return context -> {
				for (int i = 0; i + 1 < args.size(); i += 2) {
					if (args.get(i).eval(context) != 0.0) {
						return args.get(i + 1).eval(context);
					}
				}
				return args.get(args.size() - 1).eval(context);
			};
		}

		private static Node in(List<Node> args) {
			arity("in", args, 2, Integer.MAX_VALUE);
			return context -> {
				double value = args.get(0).eval(context);
				for (int i = 1; i < args.size(); i++) {
					if (value == args.get(i).eval(context)) {
						return 1.0;
					}
				}
				return 0.0;
			};
		}

		/**
		 * {@code smooth(id, value, up, down)}, where {@code down} may be left out (it is then {@code up}) and so may the id:
		 * {@code smooth(value, up, down)} and {@code smooth(value, up)}. With three arguments, a plain number first is the id.
		 *
		 * <p>The id is a number written in the text, which is how a pack says which call is which: were it computed, a pack could
		 * make a new one every frame. A call without one is named by its place in the text ({@code implicitId}).
		 */
		private static Node smooth(List<Node> args, IntSupplier implicitId) {
			arity("smooth", args, 2, 4);
			boolean named = args.size() == 4 || args.size() == 3 && args.get(0) instanceof Constant;
			if (named && !(args.get(0) instanceof Constant)) {
				throw new ParseException("The first argument of a smooth with four arguments is a plain number that names it, not an expression");
			}
			int id = named ? (int) ((Constant) args.get(0)).value() : implicitId.getAsInt();
			List<Node> rest = args.subList(named ? 1 : 0, args.size());
			Node value = rest.get(0);
			Node up = rest.get(1);
			Node down = rest.size() > 2 ? rest.get(2) : up;
			return context -> {
				double upSeconds = finite(up.eval(context));
				return context.smooth(id, finite(value.eval(context)), upSeconds, down == up ? upSeconds : finite(down.eval(context)));
			};
		}
	}
}
