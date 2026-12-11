package me.hazch.pvpclient.core.lang;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

import com.google.gson.JsonParseException;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import me.hazch.pvpclient.core.module.Feature;

/**
 * One language file: a flat JSON object of key to text, such as {@code "feature.pvp.rawInput.name": "Raw input"}.
 * The file may come from the network, so anything but that shape rejects it whole, and a text that would not fit
 * its card (or carries formatting codes or line breaks) is skipped on its own. The reader is left strict (its
 * default). Uses only Gson 2.10 APIs, the version the 1.8.9 game loads, and never nests, so Gson's lack of a depth
 * limit there does not matter.
 *
 * @param skipped how many texts were left out for breaking a rule
 */
public record LangFile(Map<String, String> entries, int skipped) {

	public static final int MAX_BYTES = 256 * 1024;

	/** What 1.8.9 clients up to 0.1.2 accept; the card files they download must stay under it. */
	public static final int RELEASED_MAX_BYTES = 64 * 1024;
	public static final int RELEASED_MAX_ENTRIES = 2_000;

	static final int MAX_ENTRIES = 10_000;
	static final int MAX_TEXT = 300;

	/** Two to six dot-separated parts of letters and digits. */
	private static final Pattern KEY = Pattern.compile("[A-Za-z0-9]{1,40}(\\.[A-Za-z0-9]{1,40}){1,5}");
	private static final char FORMATTING = '§';

	public LangFile {
		entries = Map.copyOf(entries);
	}

	public static LangFile parse(byte[] json) throws IOException {
		if (json.length > MAX_BYTES) {
			throw new IOException("A language file is over the limit of " + MAX_BYTES + " bytes");
		}
		Map<String, String> entries = new HashMap<>();
		int skipped = 0;
		try (JsonReader reader = new JsonReader(
			new InputStreamReader(new ByteArrayInputStream(json), StandardCharsets.UTF_8))) {
			reader.beginObject();
			while (reader.hasNext()) {
				String key = reader.nextName();
				if (reader.peek() != JsonToken.STRING) {
					// The key is not logged: it is unchecked input.
					throw new IOException("A language entry is not a text");
				}
				String text = reader.nextString().strip();
				if (entries.size() < MAX_ENTRIES && isValid(key, text)) {
					entries.put(key, text);
				} else {
					skipped++;
				}
			}
			reader.endObject();
			if (reader.peek() != JsonToken.END_DOCUMENT) {
				throw new IOException("A language file holds more than one object");
			}
		} catch (IllegalStateException | IllegalArgumentException | JsonParseException e) {
			// Gson 2.10 throws NumberFormatException (an IllegalArgumentException) for a broken unicode escape.
			// Its messages quote the input, so they are not passed on.
			throw new IOException("A language file is not a flat JSON object of texts");
		}
		return new LangFile(entries, skipped);
	}

	/** Whether {@code key} has the shape every language file key must have. */
	public static boolean isValidKey(String key) {
		return KEY.matcher(key).matches();
	}

	private static boolean isValid(String key, String text) {
		return KEY.matcher(key).matches() && !text.isEmpty() && text.length() <= maxLength(key) && isPlain(text);
	}

	private static int maxLength(String key) {
		if (key.endsWith(".name")) {
			return Feature.MAX_NAME;
		}
		if (key.endsWith(".description")) {
			return Feature.MAX_DESCRIPTION;
		}
		return MAX_TEXT;
	}

	/**
	 * No formatting codes, and nothing invisible or that reorders text: control and format characters (such as
	 * direction overrides and zero-width spaces), line and paragraph separators, surrogates and private use.
	 */
	private static boolean isPlain(String text) {
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c == FORMATTING || isHidden(Character.getType(c))) {
				return false;
			}
		}
		return true;
	}

	private static boolean isHidden(int type) {
		return type == Character.CONTROL || type == Character.FORMAT || type == Character.LINE_SEPARATOR
			|| type == Character.PARAGRAPH_SEPARATOR || type == Character.SURROGATE || type == Character.PRIVATE_USE;
	}
}
