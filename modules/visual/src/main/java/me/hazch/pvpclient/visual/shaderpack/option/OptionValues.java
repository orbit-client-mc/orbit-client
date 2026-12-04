package me.hazch.pvpclient.visual.shaderpack.option;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import me.hazch.pvpclient.visual.shaderpack.option.ShaderOption.Form;
import me.hazch.pvpclient.visual.shaderpack.option.ShaderOption.Kind;

/** What the player chose for a pack's options; anything not chosen keeps the pack's own default. */
public record OptionValues(Map<String, String> overrides) {

	public OptionValues {
		overrides = Map.copyOf(overrides);
	}

	public static OptionValues empty() {
		return new OptionValues(Map.of());
	}

	/**
	 * The player's choice, or the pack's default if there is none or the option does not accept it (this is what ends up
	 * in the shader source, so nothing the option refuses gets through).
	 */
	public String valueOf(ShaderOption option) {
		String chosen = overrides.get(option.name());
		return chosen != null && option.accepts(chosen) ? chosen : option.defaultValue();
	}

	public boolean isOn(ShaderOption option) {
		return valueOf(option).equals("true");
	}

	public OptionValues with(String name, String value) {
		Map<String, String> copy = new HashMap<>(overrides);
		copy.put(name, value);
		return new OptionValues(copy);
	}

	/** These choices without the one for {@code name}, so the option goes back to the pack's default; this very object if there was none. */
	public OptionValues without(String name) {
		if (!overrides.containsKey(name)) {
			return this;
		}
		Map<String, String> copy = new HashMap<>(overrides);
		copy.remove(name);
		return new OptionValues(copy);
	}

	/**
	 * The macros the options define, for the conditions of {@code shaders.properties}: a switch that is on, and
	 * each value option with its value. Constants are not macros.
	 */
	public Map<String, String> macros(List<ShaderOption> options) {
		Map<String, String> macros = new HashMap<>();
		for (ShaderOption option : options) {
			if (option.form() == Form.CONST) {
				continue;
			}
			if (option.kind() == Kind.SWITCH) {
				if (isOn(option)) {
					macros.put(option.name(), "");
				}
			} else {
				macros.put(option.name(), valueOf(option));
			}
		}
		return macros;
	}

	/** One {@code NAME=value} line per choice, sorted by name. */
	public String serialize() {
		StringBuilder out = new StringBuilder();
		new TreeMap<>(overrides).forEach((name, value) -> out.append(name).append('=').append(value).append('\n'));
		return out.toString();
	}

	/** Reads {@link #serialize()} output; lines for unknown options or with a value the option refuses are dropped. */
	public static OptionValues parse(String text, List<ShaderOption> options) {
		Map<String, ShaderOption> byName = new HashMap<>();
		options.forEach(option -> byName.putIfAbsent(option.name(), option));
		Map<String, String> chosen = new HashMap<>();
		for (String line : (Iterable<String>) text.lines()::iterator) {
			int equals = line.indexOf('=');
			if (equals <= 0 || line.startsWith("#")) {
				continue;
			}
			String name = line.substring(0, equals).strip();
			String value = line.substring(equals + 1).strip();
			ShaderOption option = byName.get(name);
			if (option != null && option.accepts(value)) {
				chosen.put(name, value);
			}
		}
		return new OptionValues(chosen);
	}
}
