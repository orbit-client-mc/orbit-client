package me.hazch.pvpclient.waypoints;

import java.lang.ref.WeakReference;

/**
 * Remembers the connection a server transfer opened, without keeping it alive: only the latest one counts, since any
 * other connection is a different object. Marked from the thread that connects, read from the client thread.
 */
public final class ServerTransfers {

	private static volatile WeakReference<Object> transferred = new WeakReference<>(null);

	private ServerTransfers() {
	}

	/** The client opened {@code connection} because a server transferred it there. */
	public static void arrived(Object connection) {
		transferred = new WeakReference<>(connection);
	}

	public static boolean isTransferred(Object connection) {
		return connection != null && transferred.get() == connection;
	}
}
