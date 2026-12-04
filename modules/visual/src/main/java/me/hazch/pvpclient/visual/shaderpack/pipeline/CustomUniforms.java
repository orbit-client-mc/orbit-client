package me.hazch.pvpclient.visual.shaderpack.pipeline;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import me.hazch.pvpclient.visual.shaderpack.expression.Expression;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfFloat;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfInt;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfVec2;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfVec3;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfVec4;
import me.hazch.pvpclient.visual.shaderpack.source.PackText;

/**
 * The uniforms and variables a pack defines in {@code shaders.properties} ({@code uniform.float.name = expression}). The text is
 * read once; each frame {@link #evaluate} works out every one in the order the file gives them, so an expression can use the
 * variables above it. Only {@code uniform.*} entries reach the programs; {@code variable.*} entries are names for the ones below.
 *
 * <p>Holds what {@code smooth()} remembers from frame to frame: not thread safe, render thread only. The text comes from a
 * downloaded pack, so an entry that cannot be used is left out and listed in {@link #problems()}; the rest still work.
 */
public final class CustomUniforms {

	private static final int MAX_DEFINITIONS = 256;
	private static final Pattern NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]{0,63}");
	private static final String UNIFORM = "uniform";
	private static final String VARIABLE = "variable";
	private static final int KEY_PARTS = 3;
	/** A smooth() call is remembered under its id (32 bits), the part of the definition it is in (2 bits) and the definition. */
	private static final int SMOOTH_ID_BITS = 32;
	private static final int SMOOTH_DEFINITION_SHIFT = SMOOTH_ID_BITS + 2;
	/** A vector is written vec3(a, b, c): four parts of the size of an expression, and the name and brackets around them. */
	private static final int MAX_VECTOR_CHARS = 4 * 2_000 + 32;

	/** What a definition is, and how many numbers it takes: a {@code vec3} is written {@code vec3(x, y, z)}. */
	private enum Type {
		FLOAT(1), INT(1), BOOL(1), VEC2(2), VEC3(3), VEC4(4);

		private final int size;

		Type(int size) {
			this.size = size;
		}

		boolean isVector() {
			return size > 1;
		}
	}

	/** {@code components} has {@link Type#size} expressions: one for a scalar, one per part for a vector. */
	private record Definition(String name, Type type, boolean exported, List<Expression> components) {
	}

	private static final CustomUniforms NONE = new CustomUniforms(List.of(), List.of());

	private final List<Definition> definitions;
	private final List<String> problems;
	/** What each {@code smooth()} call site has settled at so far, by definition and id. */
	private final Map<Long, Double> smoothed = new HashMap<>();

	private CustomUniforms(List<Definition> definitions, List<String> problems) {
		this.definitions = definitions;
		this.problems = problems;
	}

	/** A pack that defines none. */
	public static CustomUniforms none() {
		return NONE;
	}

	/**
	 * @param entries      the {@code uniform.*} and {@code variable.*} entries of the file, in the order it gives them
	 * @param builtinNames the names expressions may read that the renderer provides ({@link Uniforms#scalarNames()})
	 */
	public static CustomUniforms parse(Map<String, String> entries, Set<String> builtinNames) {
		List<Definition> definitions = new ArrayList<>();
		List<String> problems = new ArrayList<>();
		Set<String> defined = new HashSet<>();
		for (Map.Entry<String, String> entry : entries.entrySet()) {
			if (definitions.size() >= MAX_DEFINITIONS) {
				PackText.addProblem(problems, "More than " + MAX_DEFINITIONS + " uniforms and variables: the rest are ignored");
				break;
			}
			try {
				definitions.add(define(entry.getKey(), entry.getValue(), builtinNames, defined));
			} catch (IllegalArgumentException | Expression.ParseException e) {
				// The key and the message carry the pack's own text: cleaned and counted like every other problem.
				PackText.addProblem(problems, entry.getKey() + ": " + e.getMessage());
			}
		}
		return definitions.isEmpty() && problems.isEmpty() ? NONE : new CustomUniforms(List.copyOf(definitions), List.copyOf(problems));
	}

	private static Definition define(String key, String text, Set<String> builtinNames, Set<String> defined) {
		String[] parts = key.split("\\.", -1);
		if (parts.length != KEY_PARTS || !(parts[0].equals(UNIFORM) || parts[0].equals(VARIABLE))) {
			throw new IllegalArgumentException("not of the form uniform.<type>.<name>");
		}
		Type type = switch (parts[1]) {
			case "float" -> Type.FLOAT;
			case "int" -> Type.INT;
			case "bool" -> Type.BOOL;
			case "vec2" -> Type.VEC2;
			case "vec3" -> Type.VEC3;
			case "vec4" -> Type.VEC4;
			default -> throw new IllegalArgumentException("a '" + parts[1] + "' is not supported (float, int, bool, vec2, vec3 and vec4 are)");
		};
		boolean exported = parts[0].equals(UNIFORM);
		if (type.isVector() && !exported) {
			throw new IllegalArgumentException("only a uniform can be a vector: a variable is a float, int or bool");
		}
		String name = parts[2];
		if (!NAME.matcher(name).matches()) {
			throw new IllegalArgumentException("'" + name + "' is not a usable name");
		}
		if (builtinNames.contains(name) || defined.contains(name) || Uniforms.reservedNames().contains(name)) {
			throw new IllegalArgumentException("'" + name + "' is already a value");
		}
		List<String> sources = type.isVector() ? vectorParts(text, type) : List.of(text);
		List<Expression> components = new ArrayList<>();
		for (String source : sources) {
			components.add(Expression.parse(source, candidate -> builtinNames.contains(candidate) || defined.contains(candidate)));
		}
		defined.add(name);
		return new Definition(name, type, exported, List.copyOf(components));
	}

	/**
	 * The numbers of {@code vec3(a, b, c)} as text: what is between the commas that are not inside a bracket of their own. The
	 * count has to be right, and each number is an expression like any other, read by {@link Expression}.
	 */
	private static List<String> vectorParts(String text, Type type) {
		String constructor = type.name().toLowerCase(Locale.ROOT);
		String trimmed = text.strip();
		if (trimmed.length() > MAX_VECTOR_CHARS || !trimmed.startsWith(constructor)) {
			throw new IllegalArgumentException("a " + constructor + " is written " + constructor + "(a, b...)");
		}
		String inside = trimmed.substring(constructor.length()).strip();
		if (inside.length() < 2 || inside.charAt(0) != '(' || inside.charAt(inside.length() - 1) != ')') {
			throw new IllegalArgumentException("a " + constructor + " is written " + constructor + "(a, b...)");
		}
		List<String> parts = new ArrayList<>();
		int depth = 0;
		int start = 1;
		for (int index = 0; index < inside.length(); index++) {
			char c = inside.charAt(index);
			if (c == '(') {
				depth++;
			} else if (c == ')') {
				depth--;
				if (depth == 0 && index != inside.length() - 1) {
					throw new IllegalArgumentException("something follows the closing bracket of the " + constructor);
				}
			} else if (c == ',' && depth == 1) {
				parts.add(inside.substring(start, index));
				start = index + 1;
			}
		}
		if (depth != 0) {
			throw new IllegalArgumentException("the brackets of the " + constructor + " do not match");
		}
		parts.add(inside.substring(start, inside.length() - 1));
		if (parts.size() != type.size) {
			throw new IllegalArgumentException("a " + constructor + " takes " + type.size + " values, not " + parts.size());
		}
		return parts;
	}

	/** What is wrong with the entries that were left out, or empty. */
	public List<String> problems() {
		return problems;
	}

	public boolean isEmpty() {
		return definitions.isEmpty();
	}

	/**
	 * The uniforms for one frame.
	 *
	 * @param builtins    the values of the names the renderer provides, from {@link Uniforms#scalars}
	 * @param frameSeconds how long the last frame took, which {@code smooth()} moves its values by
	 */
	public Map<String, UniformValue> evaluate(Map<String, Double> builtins, float frameSeconds) {
		if (definitions.isEmpty()) {
			return Map.of();
		}
		Map<String, Double> values = new HashMap<>(builtins);
		Map<String, UniformValue> uniforms = new HashMap<>();
		for (int index = 0; index < definitions.size(); index++) {
			Definition definition = definitions.get(index);
			double[] results = new double[definition.components().size()];
			for (int component = 0; component < results.length; component++) {
				results[component] = definition.components().get(component).eval(contextOf(values, index, component, frameSeconds));
			}
			if (!definition.type().isVector()) {
				values.put(definition.name(), results[0]);
			}
			if (definition.exported()) {
				uniforms.put(definition.name(), uniformOf(definition.type(), results));
			}
		}
		return uniforms;
	}

	/** What one part of one definition reads: the values worked out so far, and its own memory for {@code smooth()}. */
	private Expression.Context contextOf(Map<String, Double> values, int definitionIndex, int component, float frameSeconds) {
		long owner = ((long) definitionIndex << SMOOTH_DEFINITION_SHIFT) | ((long) component << SMOOTH_ID_BITS);
		return new Expression.Context() {
			@Override
			public double variable(String name) {
				return values.getOrDefault(name, 0.0);
			}

			@Override
			public double smooth(int id, double target, double up, double down) {
				return smoothValue(owner | (id & 0xFFFFFFFFL), target, up, down, frameSeconds);
			}
		};
	}

	private static UniformValue uniformOf(Type type, double[] values) {
		return switch (type) {
			case FLOAT -> new OfFloat((float) values[0]);
			case INT -> new OfInt((int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, Math.round(values[0]))));
			case BOOL -> new OfInt(values[0] != 0.0 ? 1 : 0);
			case VEC2 -> new OfVec2((float) values[0], (float) values[1]);
			case VEC3 -> new OfVec3((float) values[0], (float) values[1], (float) values[2]);
			case VEC4 -> new OfVec4((float) values[0], (float) values[1], (float) values[2], (float) values[3]);
		};
	}

	/**
	 * {@code target} approached the way {@code smooth()} does: half of the distance is closed in {@code up} seconds while the
	 * value rises and {@code down} while it falls. The first time, there is nothing to approach from, so it is the target.
	 */
	private double smoothValue(long key, double target, double up, double down, float frameSeconds) {
		Double before = smoothed.get(key);
		double result = before == null ? target : approach(before, target, target > before ? up : down, frameSeconds);
		smoothed.put(key, result);
		return result;
	}

	private static double approach(double value, double target, double halflifeSeconds, float seconds) {
		if (!(halflifeSeconds > 0.0)) {
			return target;
		}
		return target + (value - target) * Math.pow(0.5, seconds / halflifeSeconds);
	}
}
