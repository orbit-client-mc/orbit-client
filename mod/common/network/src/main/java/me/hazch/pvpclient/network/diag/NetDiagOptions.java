package me.hazch.pvpclient.network.diag;

import me.hazch.pvpclient.core.config.Option;

/**
 * Options of the network overlay and the ping element, under {@code "network"} in {@code pvpclient.json}, declared
 * once for both clients so their keys, defaults and ranges cannot drift apart. Each element registers its own in its
 * {@code options()}; an option only one client has stays in that client's element.
 */
public final class NetDiagOptions {

	// NetOverlay.
	public static final Option.Bool DIAG_SHOW_PING = Option.bool("network", "diagPing", true);
	public static final Option.Bool DIAG_SHOW_JITTER = Option.bool("network", "diagJitter", true);
	public static final Option.Bool DIAG_SHOW_TPS = Option.bool("network", "diagTps", true);
	public static final Option.Bool DIAG_SHOW_QUEUE = Option.bool("network", "diagQueue", true);
	public static final Option.Bool DIAG_SHOW_PACKETS = Option.bool("network", "diagPackets", true);

	// PingElement.
	public static final Option.Bool PING_LATENCY_COLORS = Option.bool("network", "pingLatencyColors", false);

	private NetDiagOptions() {
	}
}
