package me.hazch.pvpclient.core.config;

import java.io.IOException;
import java.io.StringReader;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

/**
 * Reads JSON that is not trusted (a server's answer, a file anything may have written) without letting it overflow
 * the stack: nesting is counted before a tree is built, since Gson 2.10 has no nesting limit of its own, and the text
 * must be one value of standard JSON with nothing after it.
 */
public final class StrictJson {

	private static final TypeAdapter<JsonElement> ELEMENTS = new Gson().getAdapter(JsonElement.class);

	private StrictJson() {
	}

	/**
	 * @param maxDepth how many objects and arrays may be open at once
	 * @throws JsonParseException when the text is not JSON, nests deeper than {@code maxDepth} or has something after
	 *                            its value
	 */
	public static JsonElement parse(String text, int maxDepth) {
		if (isNestedTooDeeply(text, maxDepth)) {
			throw new JsonParseException("JSON nested deeper than " + maxDepth);
		}
		// Gson's usual entry points are lenient, and then the count below could be fooled; a JsonReader starts out
		// strict and the adapter leaves it that way.
		try (JsonReader reader = new JsonReader(new StringReader(text))) {
			JsonElement root = ELEMENTS.read(reader);
			if (reader.peek() != JsonToken.END_DOCUMENT) {
				throw new JsonParseException("Something follows the JSON value");
			}
			return root;
		} catch (IOException e) {
			throw new JsonParseException(e.getMessage(), e);
		}
	}

	/** The count holds because the parser is strict, where a quote can only open or close a string. */
	public static boolean isNestedTooDeeply(String text, int maxDepth) {
		int depth = 0;
		boolean inText = false;
		for (int i = 0; i < text.length(); i++) {
			char chr = text.charAt(i);
			if (inText) {
				if (chr == '\\') {
					i++;
				} else if (chr == '"') {
					inText = false;
				}
			} else if (chr == '"') {
				inText = true;
			} else if (chr == '{' || chr == '[') {
				if (++depth > maxDepth) {
					return true;
				}
			} else if (chr == '}' || chr == ']') {
				depth--;
			}
		}
		return false;
	}
}
