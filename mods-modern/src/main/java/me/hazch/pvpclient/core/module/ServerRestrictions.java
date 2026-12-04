package me.hazch.pvpclient.core.module;

import java.util.Set;

/**
 * Features the connected server does not allow. Whatever hears from the server sets them; the modules that own
 * those features check here, and the player's saved options are left as they were.
 */
public final class ServerRestrictions {

	/** Removing the wait after a missed hit. */
	public static final String HIT_DELAY_REMOVAL = "removeHitDelay";

	private static volatile Set<String> forbidden = Set.of();

	private ServerRestrictions() {
	}

	/** Replaces what the server forbids; an empty set when it forbids nothing or the connection ends. */
	public static void set(Set<String> features) {
		forbidden = Set.copyOf(features);
	}

	public static boolean isForbidden(String feature) {
		return forbidden.contains(feature);
	}
}
