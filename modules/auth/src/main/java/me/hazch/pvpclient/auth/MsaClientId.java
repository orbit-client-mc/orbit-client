package me.hazch.pvpclient.auth;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * The ID of the Azure app the Microsoft login goes through. It is public: it names the app and grants nothing.
 * The build copies it from {@code gradle.properties} into the jar, so it is there however the game is started.
 */
final class MsaClientId {

	private static final String RESOURCE = "/pvpclient-auth.properties";
	private static final String KEY = "msaClientId";
	private static final String UNFILLED = "${";

	private MsaClientId() {
	}

	/** @param property what {@code -Dpvpclient.msaClientId} says, which wins; may be null */
	static String resolve(String property, String bundled) {
		if (property != null && !property.isBlank()) {
			return property.trim();
		}
		return bundled == null || bundled.startsWith(UNFILLED) ? "" : bundled.trim();
	}

	/** The one the build put in the jar; empty when it had none. */
	static String bundled() {
		try (InputStream stream = MsaClientId.class.getResourceAsStream(RESOURCE)) {
			if (stream == null) {
				return "";
			}
			Properties properties = new Properties();
			properties.load(stream);
			return properties.getProperty(KEY, "");
		} catch (IOException e) {
			throw new IllegalStateException("Could not read " + RESOURCE + " from the jar", e);
		}
	}
}
