package me.hazch.pvpclient;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.hud.ModuleHudElement;
import me.hazch.pvpclient.core.lang.LangFile;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.ModuleFeature;
import me.hazch.pvpclient.core.module.ModuleRegistry;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Ties the language files in {@code lang/1.8.9} to the cards the built-in modules declare: the languages the client
 * ships complete have every name and description, no file keeps texts of cards that are gone, and every text fits its
 * card. Other languages may be partial; the rest falls back to English.
 */
class ModuleTextsTest {

	private static final Path LANG_FOLDER = Path.of("lang", "1.8.9");
	private static final List<String> COMPLETE_LANGUAGES = List.of("es", "en");

	private static Set<String> expectedKeys;

	@BeforeAll
	static void collectCards() throws Exception {
		expectedKeys = new TreeSet<>();
		for (ClientModule module : builtInModules()) {
			// The keys the client looks up, not rebuilt here, so a change to their shape cannot slip past.
			for (Feature feature : module.features()) {
				ModuleFeature card = new ModuleFeature(module.id(), feature);
				expectedKeys.add(card.nameKey());
				expectedKeys.add(card.descriptionKey());
			}
			for (HudElement element : module.hudElements()) {
				ModuleHudElement card = new ModuleHudElement(module.id(), element);
				expectedKeys.add(card.nameKey());
				expectedKeys.add(card.descriptionKey());
			}
		}
	}

	/** Every class each module's fabric.mod.json lists as a client module, as the game would find them. */
	private static List<ClientModule> builtInModules() throws Exception {
		List<ClientModule> modules = new ArrayList<>();
		try (Stream<Path> folders = Files.list(Path.of("modules"))) {
			for (Path folder : folders.sorted().toList()) {
				Path manifest = folder.resolve("src/main/resources/fabric.mod.json");
				if (!Files.isRegularFile(manifest)) {
					continue;
				}
				for (String className : entrypoints(manifest)) {
					modules.add((ClientModule) Class.forName(className).getDeclaredConstructor().newInstance());
				}
			}
		}
		assertThat(modules).as("built-in modules").isNotEmpty();
		return modules;
	}

	private static List<String> entrypoints(Path manifest) throws IOException {
		try (Reader reader = Files.newBufferedReader(manifest)) {
			JsonObject entrypoints = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("entrypoints");
			if (entrypoints == null || !entrypoints.has(ModuleRegistry.ENTRYPOINT)) {
				return List.of();
			}
			List<String> names = new ArrayList<>();
			entrypoints.getAsJsonArray(ModuleRegistry.ENTRYPOINT).forEach(name -> names.add(name.getAsString()));
			return names;
		}
	}

	static Map<String, LangFile> languageFiles() throws IOException {
		Map<String, LangFile> files = new TreeMap<>();
		try (Stream<Path> paths = Files.list(LANG_FOLDER)) {
			for (Path path : paths.filter(path -> path.toString().endsWith(".json")).toList()) {
				String code = path.getFileName().toString().replace(".json", "");
				files.put(code, LangFile.parse(Files.readAllBytes(path)));
			}
		}
		return files;
	}

	@Test
	void theShippedLanguagesNameAndDescribeEveryCard() throws IOException {
		Map<String, LangFile> files = languageFiles();

		for (String code : COMPLETE_LANGUAGES) {
			assertThat(files).as("language files").containsKey(code);
			assertThat(files.get(code).entries().keySet()).as("texts of %s", code).containsAll(expectedKeys);
		}
	}

	@Test
	void noFileKeepsTextsOfCardsThatAreGone() throws IOException {
		languageFiles().forEach((code, file) ->
			assertThat(expectedKeys).as("cards named in %s.json", code).containsAll(file.entries().keySet()));
	}

	@Test
	void everyTextFitsItsCard() throws IOException {
		languageFiles().forEach((code, file) ->
			assertThat(file.skipped()).as("texts of %s.json that break the limits or contain codes", code).isZero());
	}
}
