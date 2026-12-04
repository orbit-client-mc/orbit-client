package me.hazch.pvpclient.visual.shaderpack.pipeline;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * The {@code MC_GL_*} macros a pack can test: the OpenGL and GLSL versions (4.6 is 460), the vendor, the kind of
 * graphics card and each extension the driver lists. Built from the strings the driver reports.
 */
public final class GlMacros {

	private static final Pattern VERSION = Pattern.compile("^\\s*(\\d+)\\.(\\d+)");
	private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z0-9_]+");
	private static final Pattern WORDS = Pattern.compile("[^a-z0-9]+");
	private static final Set<String> VENDORS = Set.of("nvidia", "intel", "mesa", "apple");
	private static final Set<String> RENDERERS = Set.of("geforce", "quadro", "radeon", "intel", "mesa", "gallium");
	private static final int MAX_EXTENSIONS = 4096;

	private GlMacros() {
	}

	/** Every argument may be empty or null when the driver gives nothing; the matching macros are then left out. */
	public static Map<String, String> of(
			String glVersion, String glslVersion, String vendor, String renderer, Collection<String> extensions) {
		Map<String, String> macros = new TreeMap<>();
		number(glVersion, "MC_GL_VERSION", macros);
		number(glslVersion, "MC_GLSL_VERSION", macros);
		words(vendor).forEach(word -> {
			if (VENDORS.contains(word)) {
				macros.put("MC_GL_VENDOR_" + word.toUpperCase(Locale.ROOT), "1");
			}
			if (word.equals("ati") || word.equals("amd") || word.equals("advanced")) {
				macros.put("MC_GL_VENDOR_AMD", "1");
				macros.put("MC_GL_VENDOR_ATI", "1");
			}
		});
		// "X.Org" is two words once split; the dot is what makes it one name.
		if (vendor != null && vendor.toLowerCase(Locale.ROOT).replace(".", "").contains("xorg")) {
			macros.put("MC_GL_VENDOR_XORG", "1");
		}
		words(renderer).stream().filter(RENDERERS::contains)
			.forEach(word -> macros.put("MC_GL_RENDERER_" + word.toUpperCase(Locale.ROOT), "1"));
		int count = 0;
		for (String extension : extensions == null ? Set.<String>of() : extensions) {
			if (++count > MAX_EXTENSIONS) {
				break;
			}
			String name = extension.startsWith("GL_") ? extension.substring(3) : extension;
			if (IDENTIFIER.matcher(name).matches()) {
				macros.put("MC_GL_" + name, "1");
			}
		}
		return macros;
	}

	/** {@code "4.6.0 NVIDIA 551.23"} and {@code "4.60 NVIDIA"} both give 460; {@code "3.3"} gives 330. */
	private static void number(String version, String macro, Map<String, String> into) {
		if (version == null) {
			return;
		}
		var matcher = VERSION.matcher(version);
		if (!matcher.find()) {
			return;
		}
		String minor = (matcher.group(2) + "0").substring(0, 2);
		into.put(macro, String.valueOf(Integer.parseInt(matcher.group(1)) * 100 + Integer.parseInt(minor)));
	}

	private static List<String> words(String text) {
		if (text == null) {
			return List.of();
		}
		return Arrays.stream(WORDS.split(text.toLowerCase(Locale.ROOT))).filter(word -> !word.isEmpty()).toList();
	}
}
