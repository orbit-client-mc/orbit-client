package me.hazch.pvpclient.visual.shaderpack.pipeline;

import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import me.hazch.pvpclient.visual.shaderpack.preprocess.IncludeExpander;

/**
 * Turns the expanded text of a shader into what the driver is given: the {@code MC_*} macros are defined right after
 * the {@code #version} line (or at the top if there is none), and any further {@code #version} line, which an include
 * can bring, is blanked out because only the first one is legal.
 */
public final class SourceFinalizer {

	private static final Pattern VERSION = Pattern.compile("^\\s*#\\s*version\\b.*$");
	private static final Pattern VERSION_NUMBER = Pattern.compile("^\\s*#\\s*version\\s+(\\d{1,4})\\b");
	/** The first version with {@code texelFetch} and friends; OptiFine's drivers took them under 120 with an extension, Iris moves every pack up. */
	private static final int FIRST_VERSION_WITH_TEXEL_ACCESS = 130;
	/** What a {@code #version 120} shader cannot use on its own, and that some packs use anyway because Iris upgrades their version. */
	private static final Pattern NEEDS_NEWER_GLSL = Pattern.compile(
		"\\b(?:texelFetch(?:Offset)?|textureSize|textureLod|textureGrad|textureGather|textureOffset|floatBitsTo(?:Int|Uint)|intBitsToFloat|uvec[234]|uint)\\b");
	private static final String UPGRADED_VERSION = "#version 330 compatibility";

	private SourceFinalizer() {
	}

	/**
	 * @param source     the shader after includes and options
	 * @param addedLines how many lines the macros add, so a line number in a driver message is that many past the
	 *                   {@code #version} line of {@code source}
	 */
	public record Finished(String source, int addedLines) {
	}

	public static Finished finish(String rawSource, Map<String, String> macros) {
		String source = withoutControlCharacters(rawSource);
		StringBuilder definitions = new StringBuilder();
		new TreeMap<>(macros).forEach((name, value) ->
			definitions.append("#define ").append(name).append(value.isEmpty() ? "" : " " + value).append('\n'));
		int added = macros.size();
		StringBuilder out = new StringBuilder(source.length() + definitions.length());
		boolean versionSeen = false;
		boolean inBlockComment = false;
		for (String line : (Iterable<String>) source.lines()::iterator) {
			boolean isVersion = !inBlockComment && VERSION.matcher(line).matches();
			inBlockComment = IncludeExpander.endsInsideBlockComment(line, inBlockComment);
			if (isVersion && versionSeen) {
				out.append('\n');
				continue;
			}
			out.append(isVersion ? versionLine(line, source) : line).append('\n');
			if (isVersion) {
				versionSeen = true;
				out.append(definitions);
			}
		}
		if (!versionSeen) {
			out.insert(0, definitions);
		}
		return new Finished(out.toString(), added);
	}

	/**
	 * The pack's own version line, or the one that lets a pack written for a newer GLSL than it says compile: a shader that
	 * declares a version under 130 and still reads texels with {@code texelFetch} is moved to 330 compatibility, where
	 * everything a 120 shader uses (varying, gl_FragData, texture2D...) is still legal.
	 */
	private static String versionLine(String line, String source) {
		var number = VERSION_NUMBER.matcher(line);
		if (number.find() && Integer.parseInt(number.group(1)) < FIRST_VERSION_WITH_TEXEL_ACCESS
				&& NEEDS_NEWER_GLSL.matcher(source).find()) {
			return UPGRADED_VERSION;
		}
		return line;
	}

	/**
	 * GLSL has no use for control characters other than tab and line ends; a NUL or an escape in a downloaded shader is
	 * only a way to confuse a driver's parser, so each becomes a space.
	 */
	private static String withoutControlCharacters(String source) {
		StringBuilder out = null;
		for (int i = 0; i < source.length(); i++) {
			char c = source.charAt(i);
			boolean control = (c < ' ' && c != '\t' && c != '\n' && c != '\r') || c == 0x7f;
			if (control && out == null) {
				out = new StringBuilder(source);
			}
			if (control) {
				out.setCharAt(i, ' ');
			}
		}
		return out == null ? source : out.toString();
	}
}
