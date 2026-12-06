package me.hazch.pvpclient.performance;

import me.hazch.pvpclient.core.lang.LangText;

/** The texts of the performance module the player sees; keys under {@code text.performance}. */
public final class PerformanceTexts {

	// Key bindings
	public static final LangText KEY_PROFILER_OVERLAY = LangText.of("text.performance.key.profilerOverlay",
		"Perfilador (overlay)");
	public static final LangText KEY_PROFILER_RECORD = LangText.of("text.performance.key.profilerRecord",
		"Perfilador (grabar 30 s)");

	private PerformanceTexts() {
	}
}
