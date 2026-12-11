package me.hazch.pvpclient.network;

import java.util.List;
import java.util.stream.Stream;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.network.diag.NetOverlay;
import me.hazch.pvpclient.network.diag.PingElement;

/** Options of the network module, stored under {@code "network"} in {@code pvpclient.json}. */
public final class NetworkOptions {

	/**
	 * Interpolate other players over fewer ticks when the connection is steady (see
	 * {@link me.hazch.pvpclient.network.interpolation.InterpolationSteps}), so they are drawn closer to where the
	 * server has them. Purely visual and sends nothing, but it is an advantage, so it is off by default.
	 */
	public static final Option.Bool REDUCED_INTERPOLATION = Option.bool("network", "reducedInterpolation", false);

	public static final List<Option<?>> ALL = Stream.of(List.<Option<?>>of(REDUCED_INTERPOLATION), NetOverlay.options(),
		PingElement.options())
		.<Option<?>>flatMap(List::stream)
		.toList();

	private NetworkOptions() {
	}
}
