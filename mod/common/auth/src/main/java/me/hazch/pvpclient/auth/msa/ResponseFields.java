package me.hazch.pvpclient.auth.msa;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.regex.Pattern;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Reads the fields of the login chain's answers. A field that is missing, of another type or not shaped like what
 * the services send is refused with an {@link AuthException}, never an unchecked exception.
 */
final class ResponseFields {

	/** Tokens of the chain are a few KB; anything far bigger is not one. */
	private static final int MAX_TOKEN_LENGTH = 16 * 1024;
	private static final int MAX_URI_LENGTH = 256;
	/** Printable ASCII without spaces: what tokens and URIs are made of, and safe in an HTTP header. */
	private static final Pattern VISIBLE_ASCII = Pattern.compile("[\\x21-\\x7E]+");
	/** Plain digits only: the text of a number is checked before it is converted, so no exponent or fraction. */
	private static final Pattern SMALL_NUMBER = Pattern.compile("\\d{1,9}");
	private static final Pattern LONG_NUMBER = Pattern.compile("\\d{1,18}");
	private static final String[] VERIFICATION_HOSTS = {"microsoft.com", "live.com"};

	private ResponseFields() {
	}

	static String text(JsonObject json, String key, Pattern format) throws AuthException {
		JsonElement value = json.get(key);
		if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
			throw missing(key);
		}
		String text = value.getAsString();
		if (!format.matcher(text).matches()) {
			throw invalid(key);
		}
		return text;
	}

	/** An opaque credential: printable, bounded; never put it in a message. */
	static String token(JsonObject json, String key) throws AuthException {
		String token = text(json, key, VISIBLE_ASCII);
		if (token.length() > MAX_TOKEN_LENGTH) {
			throw invalid(key);
		}
		return token;
	}

	/** A whole number of seconds between {@code min} and {@code max}. */
	static int seconds(JsonObject json, String key, int min, int max) throws AuthException {
		JsonElement value = json.get(key);
		if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
			throw missing(key);
		}
		String digits = value.getAsString();
		if (!SMALL_NUMBER.matcher(digits).matches()) {
			throw invalid(key);
		}
		int seconds = Integer.parseInt(digits);
		if (seconds < min || seconds > max) {
			throw invalid(key);
		}
		return seconds;
	}

	/** The page the player is told to open: https on a Microsoft host, or the field is refused. */
	static URI verificationUri(JsonObject json, String key) throws AuthException {
		String text = text(json, key, VISIBLE_ASCII);
		if (text.length() > MAX_URI_LENGTH) {
			throw invalid(key);
		}
		try {
			URI uri = new URI(text);
			if (!"https".equalsIgnoreCase(uri.getScheme()) || !isVerificationHost(uri.getHost())) {
				throw invalid(key);
			}
			return uri;
		} catch (URISyntaxException e) {
			throw invalid(key);
		}
	}

	/** An optional non-negative number, or {@code fallback} when absent or not one. */
	static long optionalLong(JsonObject json, String key, long fallback) {
		JsonElement value = json.get(key);
		if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
			return fallback;
		}
		String digits = value.getAsString();
		return LONG_NUMBER.matcher(digits).matches() ? Long.parseLong(digits) : fallback;
	}

	/** An optional string matching {@code format}, or {@code fallback}. */
	static String optionalText(JsonObject json, String key, Pattern format, String fallback) {
		JsonElement value = json.get(key);
		if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
			return fallback;
		}
		String text = value.getAsString();
		return format.matcher(text).matches() ? text : fallback;
	}

	private static boolean isVerificationHost(String host) {
		if (host == null) {
			return false;
		}
		String lower = host.toLowerCase(Locale.ROOT);
		for (String allowed : VERIFICATION_HOSTS) {
			if (lower.equals(allowed) || lower.endsWith("." + allowed)) {
				return true;
			}
		}
		return false;
	}

	private static AuthException missing(String key) {
		return new AuthException("Unexpected login response: missing " + key);
	}

	private static AuthException invalid(String key) {
		return new AuthException("Unexpected login response: invalid " + key);
	}
}
