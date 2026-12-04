package me.hazch.pvpclient.visual.shaderpack.option;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import me.hazch.pvpclient.visual.shaderpack.option.ShaderOption.Form;
import me.hazch.pvpclient.visual.shaderpack.option.ShaderOption.Kind;

/**
 * Writes the player's choices into a shader source, the way OptiFine does: a switch's {@code #define} is commented
 * out or restored, a value is replaced in place. An option declared in several files changes in all of them. Options
 * the pack declares inconsistently ({@link ShaderOption#conflicting()}) are left alone.
 */
public final class OptionApplier {

	private OptionApplier() {
	}

	/**
	 * {@code options} are those of the whole pack. A text that none of them changes is returned as it is; otherwise
	 * the result uses plain line feeds.
	 */
	public static String apply(String text, List<ShaderOption> options, OptionValues values) {
		Map<String, ShaderOption> changeable = new HashMap<>();
		for (ShaderOption option : options) {
			if (!option.conflicting()) {
				changeable.putIfAbsent(option.name(), option);
			}
		}
		if (changeable.isEmpty()) {
			return text;
		}
		StringBuilder out = new StringBuilder(text.length());
		boolean changed = false;
		for (String line : (Iterable<String>) text.lines()::iterator) {
			String rewritten = line.length() > OptionParser.MAX_LINE_LENGTH ? line : rewrite(line, changeable, values);
			changed |= !rewritten.equals(line);
			out.append(rewritten).append('\n');
		}
		return changed ? out.toString() : text;
	}

	private static String rewrite(String line, Map<String, ShaderOption> options, OptionValues values) {
		Matcher define = OptionParser.DEFINE.matcher(line);
		if (define.matches()) {
			ShaderOption option = options.get(define.group("name"));
			return option != null && option.form() == Form.DEFINE ? rewriteDefine(define, option, values) : line;
		}
		Matcher constant = OptionParser.CONST.matcher(line);
		if (constant.matches()) {
			ShaderOption option = options.get(constant.group("name"));
			if (option != null && option.form() == Form.CONST) {
				return constant.group("indent") + "const " + constant.group("type") + " " + option.name() + " = "
					+ values.valueOf(option) + ";" + constant.group("rest");
			}
		}
		return line;
	}

	private static String rewriteDefine(Matcher define, ShaderOption option, OptionValues values) {
		String indent = define.group("indent");
		String directive = define.group("directive");
		String rest = define.group("rest");
		if (option.kind() == Kind.SWITCH && define.group("value") == null) {
			return indent + (values.isOn(option) ? "" : "// ") + directive + option.name() + rest;
		}
		boolean listed = rest.contains("[") && rest.contains("]");
		if (option.kind() == Kind.VALUE && define.group("value") != null && define.group("off") == null && listed) {
			return indent + directive + option.name() + " " + values.valueOf(option) + rest;
		}
		return define.group();
	}
}
