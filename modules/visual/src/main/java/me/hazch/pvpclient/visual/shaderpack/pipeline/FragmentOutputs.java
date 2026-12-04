package me.hazch.pvpclient.visual.shaderpack.pipeline;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which colour outputs a fragment shader's code writes: {@code gl_FragData[N]} entries and {@code layout(location = N) out}
 * declarations. Comments do not count.
 */
final class FragmentOutputs {

	/** Short and bounded: the text is a downloaded pack's. */
	private static final Pattern FRAG_DATA = Pattern.compile("gl_FragData\\s{0,16}\\[\\s{0,16}([0-9]{1,3})\\s{0,16}\\]");
	private static final Pattern LAYOUT_LOCATION =
		Pattern.compile("layout\\s{0,16}\\(\\s{0,16}location\\s{0,16}=\\s{0,16}([0-9]{1,3})\\s{0,16}\\)\\s{0,16}out\\b");

	private FragmentOutputs() {
	}

	/** The highest output index the code uses; 0 when it only uses {@code gl_FragColor} or nothing at all. */
	static int highestWritten(String source) {
		String code = withoutComments(source);
		return Math.max(highest(FRAG_DATA.matcher(code)), highest(LAYOUT_LOCATION.matcher(code)));
	}

	private static int highest(Matcher matcher) {
		int highest = 0;
		while (matcher.find()) {
			highest = Math.max(highest, Integer.parseInt(matcher.group(1)));
		}
		return highest;
	}

	/** The text with {@code /* *}{@code /} and {@code //} comments blanked out (a line break stays a line break). One pass, no backtracking. */
	static String withoutComments(String source) {
		StringBuilder code = new StringBuilder(source.length());
		int i = 0;
		int length = source.length();
		while (i < length) {
			char c = source.charAt(i);
			char next = i + 1 < length ? source.charAt(i + 1) : '\0';
			if (c == '/' && next == '/') {
				i = skipLineComment(source, i, length);
			} else if (c == '/' && next == '*') {
				int end = source.indexOf("*/", i + 2);
				i = end < 0 ? length : end + 2;
				code.append(' ');
			} else {
				code.append(c);
				i++;
			}
		}
		return code.toString();
	}

	private static int skipLineComment(String source, int start, int length) {
		int i = start;
		while (i < length && source.charAt(i) != '\n') {
			i++;
		}
		return i;
	}
}
