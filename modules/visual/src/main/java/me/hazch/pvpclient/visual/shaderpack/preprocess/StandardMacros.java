package me.hazch.pvpclient.visual.shaderpack.preprocess;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** The macros a shader pack can always rely on, as OptiFine defines them. GL-specific macros need a context, so they come later. */
public final class StandardMacros {

	/** Minecraft 1.8.9 written as 1.08.09 without dots, the way OptiFine numbers versions. */
	private static final String MC_VERSION = "10809";

	private StandardMacros() {
	}

	/** {@code MC_VERSION} and the one {@code MC_OS_*} macro for the operating system called {@code osName}. */
	public static Map<String, String> minecraft(String osName) {
		Map<String, String> macros = new HashMap<>();
		macros.put("MC_VERSION", MC_VERSION);
		macros.put(osMacro(osName.toLowerCase(Locale.ROOT)), "");
		return macros;
	}

	private static String osMacro(String lowerCaseName) {
		// Darwin contains "win", so macOS is tested first.
		if (lowerCaseName.contains("mac") || lowerCaseName.contains("darwin")) {
			return "MC_OS_MAC";
		}
		if (lowerCaseName.contains("win")) {
			return "MC_OS_WINDOWS";
		}
		if (lowerCaseName.contains("linux") || lowerCaseName.contains("unix")) {
			return "MC_OS_LINUX";
		}
		return "MC_OS_UNKNOWN";
	}
}
