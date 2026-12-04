package me.hazch.pvpclient.visual.shaderpack.settings;

import java.util.Optional;
import me.hazch.pvpclient.visual.shaderpack.lang.PackLang;
import me.hazch.pvpclient.visual.shaderpack.option.OptionValues;
import me.hazch.pvpclient.visual.shaderpack.option.ShaderOption;
import me.hazch.pvpclient.visual.shaderpack.option.ShaderOption.Kind;
import me.hazch.pvpclient.visual.shaderpack.source.PackText;

/**
 * What a settings screen writes for an option: its name and value as the pack's language file words them (colour codes taken
 * out, anything unsafe replaced), and its tooltip. A switch the pack does not translate reads ON or OFF.
 */
public final class OptionText {

	/** The longest text kept; the screen cuts it to the width of the button anyway. */
	static final int MAX_LENGTH = 120;
	private static final String CHANGED_MARK = "§e";

	private OptionText() {
	}

	public static String label(ShaderOption option, PackLang lang) {
		return PackText.display(lang.optionLabel(option.name()), MAX_LENGTH);
	}

	/** The value with the pack's prefix and suffix. */
	public static String value(ShaderOption option, OptionValues values, PackLang lang) {
		String raw = values.valueOf(option);
		String shown = lang.valueLabel(option.name(), raw);
		if (option.kind() == Kind.SWITCH && shown.equals(raw)) {
			shown = values.isOn(option) ? "ON" : "OFF";
		}
		return PackText.display(lang.prefix(option.name()) + shown + lang.suffix(option.name()), MAX_LENGTH);
	}

	/** {@code label: value}, in yellow if the player changed it from the pack's default. */
	public static String line(ShaderOption option, OptionValues values, PackLang lang) {
		String text = label(option, lang) + ": " + value(option, values, lang);
		return isChanged(option, values) ? CHANGED_MARK + text : text;
	}

	public static boolean isChanged(ShaderOption option, OptionValues values) {
		return !values.valueOf(option).equals(option.defaultValue());
	}

	/** The pack's text for the option, or else the comment next to it in the source; empty if there is none. */
	public static Optional<String> comment(ShaderOption option, PackLang lang) {
		return lang.optionComment(option.name())
			.or(() -> Optional.ofNullable(option.comment()))
			.map(text -> PackText.display(text, MAX_LENGTH))
			.filter(text -> !text.isBlank());
	}
}
