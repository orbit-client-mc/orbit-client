package me.hazch.pvpclient.cosmetics.list;

import java.io.IOException;
import java.io.StringReader;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

/**
 * Reads {@code list.json}. The game runs with Gson 2.10, so this streams with a {@link JsonReader} (strict unless
 * told otherwise): only the known shape is ever descended into, and {@code skipValue} passes over the rest without
 * recursion.
 */
public final class BadgeListParser {

	public static final int MAX_ENTRIES = 20_000;
	private static final int FORMAT = 1;
	private static final int PREMIUM_UUID_VERSION = 4;
	private static final Pattern UUID_TEXT =
		Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

	private BadgeListParser() {
	}

	public static BadgeList parse(byte[] json) {
		try (JsonReader reader = new JsonReader(new StringReader(utf8(json)))) {
			BadgeList list = readList(reader);
			if (reader.peek() != JsonToken.END_DOCUMENT) {
				throw new RejectedListException("something follows the list");
			}
			return list;
		} catch (IOException | IllegalStateException | NumberFormatException e) {
			throw new RejectedListException("the list is not the expected JSON");
		}
	}

	private static BadgeList readList(JsonReader reader) throws IOException {
		Long format = null;
		Long sequence = null;
		Map<UUID, BadgeKind> entries = null;
		reader.beginObject();
		while (reader.hasNext()) {
			switch (reader.nextName()) {
				case "format" -> format = wholeNumber(reader);
				case "sequence" -> sequence = wholeNumber(reader);
				case "entries" -> entries = readEntries(reader);
				default -> reader.skipValue();
			}
		}
		reader.endObject();
		if (format == null || format != FORMAT) {
			throw new RejectedListException("unsupported list format; a newer client may be needed");
		}
		if (sequence == null || sequence < 0 || entries == null) {
			throw new RejectedListException("the list is missing its sequence or entries");
		}
		return new BadgeList(sequence, entries);
	}

	private static long wholeNumber(JsonReader reader) throws IOException {
		if (reader.peek() != JsonToken.NUMBER) {
			throw new RejectedListException("a number was expected");
		}
		try {
			return new BigDecimal(reader.nextString()).longValueExact();
		} catch (ArithmeticException e) {
			throw new RejectedListException("a whole number was expected");
		}
	}

	private static Map<UUID, BadgeKind> readEntries(JsonReader reader) throws IOException {
		Map<UUID, BadgeKind> entries = new HashMap<>();
		Set<UUID> seen = new HashSet<>();
		int count = 0;
		reader.beginArray();
		while (reader.hasNext()) {
			if (++count > MAX_ENTRIES) {
				throw new RejectedListException("the list has too many entries");
			}
			readEntry(reader, seen, entries);
		}
		reader.endArray();
		return entries;
	}

	/** An entry with a missing or unknown part is skipped; a player listed twice makes the whole list suspect. */
	private static void readEntry(JsonReader reader, Set<UUID> seen, Map<UUID, BadgeKind> entries) throws IOException {
		String uuid = null;
		String kind = null;
		reader.beginObject();
		while (reader.hasNext()) {
			switch (reader.nextName()) {
				case "uuid" -> uuid = textOrSkip(reader);
				case "kind" -> kind = textOrSkip(reader);
				default -> reader.skipValue();
			}
		}
		reader.endObject();
		Optional<UUID> player = premiumUuid(uuid);
		if (player.isEmpty()) {
			return;
		}
		if (!seen.add(player.get())) {
			throw new RejectedListException("a player is listed twice");
		}
		BadgeKind.byId(kind).ifPresent(known -> entries.put(player.get(), known));
	}

	private static String textOrSkip(JsonReader reader) throws IOException {
		if (reader.peek() == JsonToken.STRING) {
			return reader.nextString();
		}
		reader.skipValue();
		return null;
	}

	private static Optional<UUID> premiumUuid(String text) {
		if (text == null || !UUID_TEXT.matcher(text).matches()) {
			return Optional.empty();
		}
		UUID uuid = UUID.fromString(text);
		return uuid.version() == PREMIUM_UUID_VERSION ? Optional.of(uuid) : Optional.empty();
	}

	private static String utf8(byte[] bytes) {
		try {
			return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
		} catch (CharacterCodingException e) {
			throw new RejectedListException("the list is not UTF-8");
		}
	}
}
