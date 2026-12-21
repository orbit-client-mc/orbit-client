package me.hazch.pvpclient;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

/**
 * The key bindings and their category are named through the game's own translation files, under
 * {@code assets/pvpclient/lang}. The game falls back to {@code en_us}, not to another Spanish, so every file the
 * client ships must name every binding.
 */
class KeyBindingTextsTest {

	private static final Path FOLDER = Path.of("src", "main", "resources", "assets", "pvpclient", "lang");
	private static final List<String> LANGUAGES = List.of("en_us", "es_es", "es_ar", "es_mx");
	/** The bindings the client registers and the category of the Controls screen they are listed under. */
	private static final List<String> KEYS = List.of("key.pvpclient.menu", "key.pvpclient.zoom", "key.pvpclient.freelook",
		"key.pvpclient.waypoints.add", "key.pvpclient.waypoints.list", "key.pvpclient.waypoints.nextProfile",
		"key.pvpclient.editCape", "key.pvpclient.network.diagnostics", "key.category.pvpclient.orbit");

	private static Map<String, String> read(String code) throws IOException {
		Map<String, String> texts = new TreeMap<>();
		try (Reader reader = Files.newBufferedReader(FOLDER.resolve(code + ".json"))) {
			JsonParser.parseReader(reader).getAsJsonObject().entrySet()
				.forEach(entry -> texts.put(entry.getKey(), entry.getValue().getAsString()));
		}
		return texts;
	}

	@Test
	void everyShippedLanguageNamesEveryBinding() throws IOException {
		Map<String, String> english = read("en_us");
		assertThat(english).containsOnlyKeys(KEYS);
		for (String code : LANGUAGES) {
			Map<String, String> texts = read(code);
			assertThat(texts.keySet()).as("keys of %s.json", code).isEqualTo(english.keySet());
			assertThat(texts.values()).as("texts of %s.json", code).allSatisfy(text -> assertThat(text).isNotBlank());
		}
	}
}
