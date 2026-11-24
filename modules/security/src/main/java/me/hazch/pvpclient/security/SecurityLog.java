package me.hazch.pvpclient.security;

import me.hazch.pvpclient.core.log.ThrottledLogger;
import org.apache.logging.log4j.LogManager;

/** Shared, rate-limited logger for rejected packets: one line per guard every few seconds at most. */
public final class SecurityLog {

	private static final ThrottledLogger LOGGER = new ThrottledLogger(LogManager.getLogger("PvPClient/Security"));

	private SecurityLog() {
	}

	/** @param guard fixed identifier of the guard that fired; never put packet data in it */
	public static void rejected(String guard, String detail, Object... params) {
		LOGGER.warn(guard, "[" + guard + "] blocked: " + detail, params);
	}
}
