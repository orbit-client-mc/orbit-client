package me.hazch.pvpclient.network;

import me.hazch.pvpclient.core.lang.LangText;

/**
 * The network texts only the 1.8.9 client shows: its Controls name for the diagnostics key, and the interpolation
 * line of the reduced interpolation it alone has. The shared diagnostics lines are in {@link NetworkTexts}.
 */
public final class LegacyNetworkTexts {

	// Key bindings
	public static final LangText KEY_DIAGNOSTICS = LangText.of("text.network.key.diagnostics", "Diagnóstico de red");

	public static final LangText INTERPOLATION = LangText.of("text.network.diag.interpolation", "Interpolación {0}");

	// Interpolation steps
	public static final LangText TICKS_VANILLA = LangText.of("text.network.interpolation.vanilla",
		"{0} ticks (vanilla)");
	public static final LangText ONE_TICK_ADAPTIVE = LangText.of("text.network.interpolation.adaptiveOne",
		"1 tick (adaptativa)");
	public static final LangText TICKS_ADAPTIVE = LangText.of("text.network.interpolation.adaptive",
		"{0} ticks (adaptativa)");

	private LegacyNetworkTexts() {
	}
}
