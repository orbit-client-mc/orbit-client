package me.hazch.pvpclient.core.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.apache.logging.log4j.LogManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigStoreTest {

	enum Mode {
		VANILLA, OFF
	}

	private static final Option.Bool ENABLED = Option.bool("hud", "enabled", true);
	private static final Option.Choice<Mode> MODE = Option.choice("pvp", "hitDelay", Mode.class, Mode.VANILLA);
	private static final Option.IntRange SCALE = Option.intRange("hud", "scale", 50, 200, 100);
	private static final List<Option<?>> OPTIONS = List.of(ENABLED, MODE, SCALE);

	@TempDir
	Path dir;

	private ConfigStore load() {
		return ConfigStore.load(dir.resolve("pvpclient.json"), OPTIONS, LogManager.getLogger("test"));
	}

	private JsonObject readFile() throws IOException {
		return JsonParser.parseString(Files.readString(dir.resolve("pvpclient.json"))).getAsJsonObject();
	}

	private void writeFile(String json) throws IOException {
		Files.writeString(dir.resolve("pvpclient.json"), json);
	}

	@Test
	void missingFileUsesDefaultsAndWritesThem() throws IOException {
		ConfigStore store = load();

		assertThat(store.get(MODE)).isEqualTo(Mode.VANILLA);
		assertThat(store.get(SCALE)).isEqualTo(100);
		assertThat(readFile().getAsJsonObject("pvp").get("hitDelay").getAsString()).isEqualTo("vanilla");
		assertThat(readFile().get("schema").getAsInt()).isEqualTo(ConfigStore.SCHEMA);
	}

	@Test
	void readsValidValues() throws IOException {
		writeFile("{\"schema\":1,\"pvp\":{\"hitDelay\":\"off\"},\"hud\":{\"enabled\":false,\"scale\":150}}");

		ConfigStore store = load();

		assertThat(store.get(MODE)).isEqualTo(Mode.OFF);
		assertThat(store.get(ENABLED)).isFalse();
		assertThat(store.get(SCALE)).isEqualTo(150);
	}

	@Test
	void invalidValuesFallBackToDefaults() throws IOException {
		writeFile("{\"schema\":1,\"pvp\":{\"hitDelay\":\"turbo\"},\"hud\":{\"enabled\":\"yes\",\"scale\":9000}}");

		ConfigStore store = load();

		assertThat(store.get(MODE)).isEqualTo(Mode.VANILLA);
		assertThat(store.get(ENABLED)).isTrue();
		assertThat(store.get(SCALE)).isEqualTo(100);
	}

	@Test
	void setPersistsAndKeepsUnknownKeys() throws IOException {
		writeFile("{\"schema\":1,\"zoom\":{\"key\":\"c\"},\"pvp\":{\"hitDelay\":\"vanilla\",\"future\":1}}");
		ConfigStore store = load();

		store.set(MODE, Mode.OFF);

		JsonObject saved = readFile();
		assertThat(saved.getAsJsonObject("pvp").get("hitDelay").getAsString()).isEqualTo("off");
		assertThat(saved.getAsJsonObject("pvp").get("future").getAsInt()).isEqualTo(1);
		assertThat(saved.getAsJsonObject("zoom").get("key").getAsString()).isEqualTo("c");
		assertThat(load().get(MODE)).isEqualTo(Mode.OFF);
	}

	@Test
	void rejectsOutOfRangeValuesOnSet() {
		ConfigStore store = load();

		assertThatIllegalArgumentException().isThrownBy(() -> store.set(SCALE, 500));
		assertThat(store.get(SCALE)).isEqualTo(100);
	}

	@Test
	void corruptFileIsBackedUpAndReplacedWithDefaults() throws IOException {
		writeFile("{ this is not json");

		ConfigStore store = load();

		assertThat(store.get(MODE)).isEqualTo(Mode.VANILLA);
		try (var files = Files.list(dir)) {
			assertThat(files.map(p -> p.getFileName().toString())).anyMatch(name -> name.startsWith("pvpclient.json.corrupt"));
		}
		assertThat(readFile().get("schema").getAsInt()).isEqualTo(ConfigStore.SCHEMA);
	}

	@Test
	void newerSchemaIsNeverOverwritten() throws IOException {
		String newer = "{\"schema\":99,\"pvp\":{\"hitDelay\":\"off\"}}";
		writeFile(newer);
		ConfigStore store = load();

		store.set(MODE, Mode.VANILLA);

		assertThat(Files.readString(dir.resolve("pvpclient.json"))).isEqualTo(newer);
		assertThat(store.get(MODE)).isEqualTo(Mode.VANILLA);
	}

	@Test
	void nonNumericSchemaIsTreatedAsCurrent() throws IOException {
		writeFile("{\"schema\":\"one\"}");

		ConfigStore store = load();

		assertThat(store.get(MODE)).isEqualTo(MODE.defaultValue());
	}

	@Test
	void duplicateOptionPathsAreRejected() {
		assertThatIllegalArgumentException().isThrownBy(() ->
			ConfigStore.load(dir.resolve("x.json"), List.of(ENABLED, Option.bool("hud", "enabled", false)), LogManager.getLogger("test")));
	}
}
