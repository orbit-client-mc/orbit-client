package me.hazch.pvpclient.waypoints;

/**
 * Which server a multiplayer connection is with, for its waypoints and the choices the player made for it. After a
 * server transfers the player elsewhere the game keeps the list entry they joined, so that entry only names the
 * server on a connection made to it directly; otherwise the real address does.
 *
 * @param listedAddress the server list entry's address, or null without one (joined from the command line)
 * @param remoteAddress {@code host:port} of the connection, or null when it has none
 * @param isTransferred whether a server sent the player to this connection
 */
public record ServerOrigin(String listedAddress, String remoteAddress, boolean isTransferred) {

	/** The address the connection's waypoints are kept under; null when there is none. */
	public String address() {
		return isTransferred || listedAddress == null ? remoteAddress : listedAddress;
	}

	/**
	 * Whether what the player chose for this server (such as turning Apollo on) may apply. A server that transfers the
	 * player cannot hand that choice on to wherever it sends them.
	 */
	public boolean keepsPlayerChoices() {
		return !isTransferred;
	}
}
