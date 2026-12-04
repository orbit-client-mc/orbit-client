package me.hazch.pvpclient.visual.shaderpack.gbuffers;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import me.hazch.pvpclient.visual.shaderpack.properties.ShaderProperties;
import me.hazch.pvpclient.visual.shaderpack.source.PackText;

/**
 * What a pack asks of the fixed-function state while one of its geometry programs draws: {@code blend.<program>} and
 * {@code alphaTest.<program>} of {@code shaders.properties}. A part the pack does not mention is left as the game set it.
 *
 * @param blend the blending to draw with, or empty to keep the game's
 * @param alphaTest the alpha test to draw with, or empty to keep the game's
 */
public record ProgramState(Optional<Blend> blend, Optional<AlphaTest> alphaTest) {

	/** A program that asks for nothing. */
	public static final ProgramState NONE = new ProgramState(Optional.empty(), Optional.empty());

	private static final String BLEND_PREFIX = "blend.";
	private static final String ALPHA_TEST_PREFIX = "alphaTest.";
	private static final int RGB_ONLY_ARGUMENTS = 2;
	private static final int SEPARATE_ARGUMENTS = 4;

	/** The values of OpenGL's {@code glBlendFunc} factors, by the names a pack writes. */
	private static final Map<String, Integer> BLEND_FACTORS = Map.ofEntries(
		Map.entry("ZERO", 0), Map.entry("ONE", 1),
		Map.entry("SRC_COLOR", 0x0300), Map.entry("ONE_MINUS_SRC_COLOR", 0x0301),
		Map.entry("SRC_ALPHA", 0x0302), Map.entry("ONE_MINUS_SRC_ALPHA", 0x0303),
		Map.entry("DST_ALPHA", 0x0304), Map.entry("ONE_MINUS_DST_ALPHA", 0x0305),
		Map.entry("DST_COLOR", 0x0306), Map.entry("ONE_MINUS_DST_COLOR", 0x0307),
		Map.entry("SRC_ALPHA_SATURATE", 0x0308));

	/** The values of OpenGL's {@code glAlphaFunc} comparisons. */
	private static final Map<String, Integer> ALPHA_FUNCTIONS = Map.of(
		"NEVER", 0x0200, "LESS", 0x0201, "EQUAL", 0x0202, "LEQUAL", 0x0203,
		"GREATER", 0x0204, "NOTEQUAL", 0x0205, "GEQUAL", 0x0206, "ALWAYS", 0x0207);

	/**
	 * Blending drawn with.
	 *
	 * @param enabled false to draw without blending, whatever the factors are
	 */
	public record Blend(boolean enabled, int sourceRgb, int destinationRgb, int sourceAlpha, int destinationAlpha) {

		static final Blend OFF = new Blend(false, 1, 0, 1, 0);
	}

	/**
	 * The alpha test drawn with: fragments whose alpha does not pass {@code function} against {@code reference} are dropped.
	 *
	 * @param enabled false to draw without the test
	 */
	public record AlphaTest(boolean enabled, int function, float reference) {

		static final AlphaTest OFF = new AlphaTest(false, ALPHA_FUNCTIONS.get("ALWAYS"), 0.0F);
	}

	/** Whether the pack asks for nothing, so the game's state can stay untouched. */
	public boolean isEmpty() {
		return blend.isEmpty() && alphaTest.isEmpty();
	}

	/**
	 * Reads what the pack asks for {@code program}. A value that cannot be read is left out and said in {@code problems}.
	 */
	public static ProgramState of(ShaderProperties properties, String program, List<String> problems) {
		Optional<Blend> blend = properties.get(BLEND_PREFIX + program)
			.flatMap(text -> parseOrReport(BLEND_PREFIX + program, text, ProgramState::parseBlend, problems));
		Optional<AlphaTest> alphaTest = properties.get(ALPHA_TEST_PREFIX + program)
			.flatMap(text -> parseOrReport(ALPHA_TEST_PREFIX + program, text, ProgramState::parseAlphaTest, problems));
		return blend.isEmpty() && alphaTest.isEmpty() ? NONE : new ProgramState(blend, alphaTest);
	}

	private static <T> Optional<T> parseOrReport(String key, String text, Function<String, Optional<T>> parser,
			List<String> problems) {
		Optional<T> parsed = parser.apply(text);
		if (parsed.isEmpty()) {
			// The text is a pack's: cleaned and cut like every other problem, since it reaches the log.
			PackText.addProblem(problems, key + ": '" + text + "' is not a value this renderer understands, so the game's own state is kept");
		}
		return parsed;
	}

	/** {@code off}, {@code <src> <dst>} or {@code <srcRGB> <dstRGB> <srcAlpha> <dstAlpha>}; empty when it is none of them. */
	static Optional<Blend> parseBlend(String text) {
		String[] words = words(text);
		if (words.length == 1 && isOff(words[0])) {
			return Optional.of(Blend.OFF);
		}
		if (words.length != RGB_ONLY_ARGUMENTS && words.length != SEPARATE_ARGUMENTS) {
			return Optional.empty();
		}
		int[] factors = new int[SEPARATE_ARGUMENTS];
		for (int i = 0; i < words.length; i++) {
			Integer factor = BLEND_FACTORS.get(words[i]);
			if (factor == null) {
				return Optional.empty();
			}
			factors[i] = factor;
		}
		if (words.length == RGB_ONLY_ARGUMENTS) {
			// Without a pair of its own the alpha channel blends like the colour.
			factors[2] = factors[0];
			factors[3] = factors[1];
		}
		return Optional.of(new Blend(true, factors[0], factors[1], factors[2], factors[3]));
	}

	/** {@code off} or {@code <function> <reference>}; empty when it is neither. */
	static Optional<AlphaTest> parseAlphaTest(String text) {
		String[] words = words(text);
		if (words.length == 1 && isOff(words[0])) {
			return Optional.of(AlphaTest.OFF);
		}
		if (words.length != RGB_ONLY_ARGUMENTS) {
			return Optional.empty();
		}
		Integer function = ALPHA_FUNCTIONS.get(words[0]);
		if (function == null) {
			return Optional.empty();
		}
		try {
			float reference = Float.parseFloat(words[1]);
			return Float.isFinite(reference) ? Optional.of(new AlphaTest(true, function, reference)) : Optional.empty();
		} catch (NumberFormatException e) {
			return Optional.empty();
		}
	}

	private static boolean isOff(String word) {
		return word.equals("OFF") || word.equals("FALSE");
	}

	private static String[] words(String text) {
		String trimmed = text.trim().toUpperCase(Locale.ROOT);
		return trimmed.isEmpty() ? new String[0] : trimmed.split("\\s+");
	}
}
