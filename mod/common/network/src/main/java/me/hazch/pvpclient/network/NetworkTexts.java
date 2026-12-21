package me.hazch.pvpclient.network;

import me.hazch.pvpclient.core.lang.LangText;

/** The lines of the network diagnostics, shared by both clients; keys under {@code text.network.diag}. */
public final class NetworkTexts {

	public static final LangText PING = LangText.of("text.network.diag.ping", "Ping {0} (tab {1})");
	public static final LangText JITTER = LangText.of("text.network.diag.jitter", "Jitter {0}");
	public static final LangText SERVER_TPS = LangText.of("text.network.diag.serverTps", "TPS servidor {0}");
	public static final LangText QUEUE = LangText.of("text.network.diag.queue", "Cola {0} (máx {1})");
	public static final LangText PACKETS = LangText.of("text.network.diag.packets", "Paquetes {0}");
	public static final LangText NOTHING_SHOWN = LangText.of("text.network.diag.nothingShown", "Red");
	public static final LangText NO_RESPONSE = LangText.of("text.network.diag.noResponse", "sin respuesta");
	public static final LangText MEASURING = LangText.of("text.network.diag.measuring", "midiendo...");

	private NetworkTexts() {
	}
}
