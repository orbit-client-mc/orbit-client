package me.hazch.pvpclient.font.catalog;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import me.hazch.pvpclient.core.font.FontCatalog.Entry;
import me.hazch.pvpclient.font.download.RemoteFont;

/**
 * Reads Fontsource's list of fonts, which is not trusted: it is read as a stream, only the flat fields wanted are
 * taken whatever else is there, and an entry that is not of the expected shape is dropped, not repaired. What is kept
 * is a font with the regular Latin file the client downloads.
 */
public final class CatalogReader {

	private static final int MAX_ENTRIES = 5000;
	private static final int MAX_FAMILY = 48;
	private static final int REGULAR = 400;
	private static final String LATIN = "latin";
	private static final String NORMAL = "normal";
	private static final Pattern CATEGORY = Pattern.compile("[a-z]+(-[a-z]+)?");
	/** Symbols have no capital H to size by. */
	private static final Set<String> NOT_TEXT = Set.of("icons");
	private static final String OTHER = "other";

	private CatalogReader() {
	}

	/** @throws IOException when the data is not a JSON array */
	public static List<Entry> parse(byte[] json) throws IOException {
		List<Entry> entries = new ArrayList<>();
		try (JsonReader reader = new JsonReader(new InputStreamReader(new ByteArrayInputStream(json), StandardCharsets.UTF_8))) {
			if (reader.peek() != JsonToken.BEGIN_ARRAY) {
				throw new IOException("The font list is not an array");
			}
			reader.beginArray();
			while (reader.hasNext() && entries.size() < MAX_ENTRIES) {
				if (reader.peek() == JsonToken.BEGIN_OBJECT) {
					readEntry(reader).ifPresent(entries::add);
				} else {
					reader.skipValue();
				}
			}
		} catch (IllegalStateException | NumberFormatException e) {
			throw new IOException("The font list is unreadable", e);
		}
		entries.sort(Comparator.comparing((Entry entry) -> entry.family().toLowerCase(Locale.ROOT)).thenComparing(Entry::id));
		return List.copyOf(entries);
	}

	private static Optional<Entry> readEntry(JsonReader reader) throws IOException {
		String id = null;
		String family = null;
		String category = null;
		List<String> subsets = List.of();
		List<Double> weights = List.of();
		List<String> styles = List.of();
		reader.beginObject();
		while (reader.hasNext()) {
			switch (reader.nextName()) {
				case "id" -> id = text(reader);
				case "family" -> family = text(reader);
				case "category" -> category = text(reader);
				case "subsets" -> subsets = texts(reader);
				case "weights" -> weights = numbers(reader);
				case "styles" -> styles = texts(reader);
				default -> reader.skipValue();
			}
		}
		reader.endObject();
		return Optional.ofNullable(entry(id, family, category, subsets, weights, styles));
	}

	private static Entry entry(String id, String family, String category, List<String> subsets, List<Double> weights,
			List<String> styles) {
		boolean hasFile = subsets.contains(LATIN) && weights.contains((double) REGULAR) && styles.contains(NORMAL);
		String kind = category != null && CATEGORY.matcher(category).matches() ? category : OTHER;
		if (!hasFile || NOT_TEXT.contains(kind) || id == null || !RemoteFont.isValidId(id) || !isShowable(family)) {
			return null;
		}
		return new Entry(id, family.strip(), kind);
	}

	private static boolean isShowable(String family) {
		return family != null && !family.isBlank() && family.length() <= MAX_FAMILY
			&& family.chars().allMatch(c -> c >= ' ' && c <= '~' || c >= 0xA1 && c <= 0xFF);
	}

	private static String text(JsonReader reader) throws IOException {
		if (reader.peek() == JsonToken.STRING) {
			return reader.nextString();
		}
		reader.skipValue();
		return null;
	}

	private static List<String> texts(JsonReader reader) throws IOException {
		List<String> values = new ArrayList<>();
		if (reader.peek() != JsonToken.BEGIN_ARRAY) {
			reader.skipValue();
			return values;
		}
		reader.beginArray();
		while (reader.hasNext()) {
			String value = text(reader);
			if (value != null) {
				values.add(value);
			}
		}
		reader.endArray();
		return values;
	}

	private static List<Double> numbers(JsonReader reader) throws IOException {
		List<Double> values = new ArrayList<>();
		if (reader.peek() != JsonToken.BEGIN_ARRAY) {
			reader.skipValue();
			return values;
		}
		reader.beginArray();
		while (reader.hasNext()) {
			if (reader.peek() == JsonToken.NUMBER) {
				values.add(reader.nextDouble());
			} else {
				reader.skipValue();
			}
		}
		reader.endArray();
		return values;
	}
}
