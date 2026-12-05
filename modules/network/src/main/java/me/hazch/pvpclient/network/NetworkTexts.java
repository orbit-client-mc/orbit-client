package me.hazch.pvpclient.network;

import me.hazch.pvpclient.core.lang.LangText;

/** The texts of the network diagnostics and its key; keys under {@code text.network}. */
public final class NetworkTexts {

	// Key bindings
	public static final LangText KEY_DIAGNOSTICS = LangText.of("text.network.key.diagnostics", "Diagnóstico de red");

	// Diagnostics lines
	public static final LangText PING = LangText.of("text.network.diag.ping", "Ping {0} (tab {1})");
	public static final LangText JITTER = LangText.of("text.network.diag.jitter", "Jitter {0}");
	public static final LangText SERVER_TPS = LangText.of("text.network.diag.serverTps", "TPS servidor {0}");
	public static final LangText QUEUE = LangText.of("text.network.diag.queue", "Cola {0} (máx {1})");
	public static final LangText PACKETS = LangText.of("text.network.diag.packets", "Paquetes {0}");
	public static final LangText INTERPOLATION = LangText.of("text.network.diag.interpolation", "Interpolación {0}");
	public static final LangText NOTHING_SHOWN = LangText.of("text.network.diag.nothingShown", "Red");
	public static final LangText NO_RESPONSE = LangText.of("text.network.diag.noResponse", "sin respuesta");
	public static final LangText MEASURING = LangText.of("text.network.diag.measuring", "midiendo...");

	// Interpolation steps
	public static final LangText TICKS_VANILLA = LangText.of("text.network.interpolation.vanilla",
		"{0} ticks (vanilla)");
	public static final LangText ONE_TICK_ADAPTIVE = LangText.of("text.network.interpolation.adaptiveOne",
		"1 tick (adaptativa)");
	public static final LangText TICKS_ADAPTIVE = LangText.of("text.network.interpolation.adaptive",
		"{0} ticks (adaptativa)");

	private NetworkTexts() {
	}
}
