package me.hazch.pvpclient.network;

import java.util.List;
import java.util.stream.Stream;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.network.diag.NetOverlay;
import me.hazch.pvpclient.network.diag.PingElement;

/** Options of the network module, stored under {@code "network"} in {@code pvpclient.json}. */
public final class NetworkOptions {

	public static final List<Option<?>> ALL = Stream.of(NetOverlay.options(), PingElement.options())
		.<Option<?>>flatMap(List::stream)
		.toList();

	private NetworkOptions() {
	}
}
