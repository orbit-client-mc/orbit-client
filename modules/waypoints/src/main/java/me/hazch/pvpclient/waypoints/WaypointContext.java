package me.hazch.pvpclient.waypoints;

import java.util.Locale;
import java.util.Optional;

/** Names the server or the singleplayer world that waypoints belong to. */
public final class WaypointContext {

	private static final String SINGLEPLAYER = "sp:";
	private static final String MULTIPLAYER = "mp:";
	private static final String DEFAULT_PORT = ":25565";

	private WaypointContext() {
	}

	public static Optional<String> of(boolean singleplayer, String saveFolder, String serverAddress) {
		if (singleplayer) {
			return saveFolder == null || saveFolder.isBlank() ? Optional.empty() : Optional.of(SINGLEPLAYER + saveFolder);
		}
		if (serverAddress == null) {
			return Optional.empty();
		}
		String address = serverAddress.strip().toLowerCase(Locale.ROOT);
		if (address.endsWith(DEFAULT_PORT)) {
			address = address.substring(0, address.length() - DEFAULT_PORT.length());
		}
		int portAt = address.lastIndexOf(':');
		String host = portAt < 0 ? address : address.substring(0, portAt);
		String port = portAt < 0 ? "" : address.substring(portAt);
		if (host.endsWith(".")) {
			host = host.substring(0, host.length() - 1);
		}
		return host.isEmpty() ? Optional.empty() : Optional.of(MULTIPLAYER + host + port);
	}

	/** The context as the player knows it: the address or the world's folder. */
	public static String label(String context) {
		return context.substring(context.indexOf(':') + 1);
	}
}
