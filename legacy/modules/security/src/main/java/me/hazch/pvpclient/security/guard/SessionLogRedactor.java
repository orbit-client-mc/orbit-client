package me.hazch.pvpclient.security.guard;

import java.util.regex.Pattern;

/**
 * Vanilla logs {@code (Session ID is token:<accessToken>:<uuid>)} on start-up, which leaks the account's
 * access token to anyone who is sent {@code latest.log}.
 */
public final class SessionLogRedactor {

	private static final Pattern SESSION_ID = Pattern.compile("Session ID is [^)]*");
	private static final String REPLACEMENT = "Session ID is <redacted>";

	private SessionLogRedactor() {
	}

	public static String redact(String message) {
		if (message == null || !message.contains("Session ID is")) {
			return message;
		}
		return SESSION_ID.matcher(message).replaceAll(REPLACEMENT);
	}
}
