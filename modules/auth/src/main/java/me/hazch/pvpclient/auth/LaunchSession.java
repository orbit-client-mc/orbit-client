package me.hazch.pvpclient.auth;

import java.util.regex.Pattern;

/** Whether the game was started with an account already signed in, as a launcher does. */
public final class LaunchSession {

	/** A Minecraft services token is a signed JSON web token; a start without an account passes a stand-in. */
	private static final Pattern WEB_TOKEN = Pattern.compile("eyJ[\\w-]+\\.[\\w-]+\\.[\\w-]+");

	private LaunchSession() {
	}

	/** @param accessToken the session's; never log it */
	public static boolean hasAccount(String accessToken) {
		return accessToken != null && WEB_TOKEN.matcher(accessToken).matches();
	}
}
