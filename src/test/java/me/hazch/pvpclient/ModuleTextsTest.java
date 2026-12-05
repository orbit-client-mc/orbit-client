package me.hazch.pvpclient;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.hud.ModuleHudElement;
import me.hazch.pvpclient.core.lang.LangFile;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.ModuleFeature;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Ties the language files in {@code lang/1.8.9} to the cards the built-in modules declare: the languages the client
 * ships complete have every name and description, no file keeps texts of cards that are gone, and every text fits its
 * card. Other languages may be partial; the rest falls back to English.
 */
class ModuleTextsTest {

	private static Set<String> expectedKeys;

	@BeforeAll
	static void collectCards() throws Exception {
		expectedKeys = new TreeSet<>();
		for (ClientModule module : BuiltInModules.load()) {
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

	static Map<String, LangFile> languageFiles() throws IOException {
		return BuiltInModules.languageFiles(BuiltInModules.LANG_FOLDER);
	}

	@Test
	void theShippedLanguagesNameAndDescribeEveryCard() throws IOException {
		Map<String, LangFile> files = languageFiles();

		for (String code : BuiltInModules.COMPLETE_LANGUAGES) {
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
	void releasedClientsCanStillReadEveryCardFile() throws IOException {
		try (Stream<Path> paths = Files.list(BuiltInModules.LANG_FOLDER)) {
			for (Path path : paths.filter(path -> path.toString().endsWith(".json")).toList()) {
				assertThat(Files.size(path)).as("size of %s", path).isLessThanOrEqualTo(LangFile.RELEASED_MAX_BYTES);
				assertThat(LangFile.parse(Files.readAllBytes(path)).entries()).as("texts of %s", path)
					.hasSizeLessThanOrEqualTo(LangFile.RELEASED_MAX_ENTRIES);
			}
		}
	}

	@Test
	void everyTextFitsItsCard() throws IOException {
		languageFiles().forEach((code, file) ->
			assertThat(file.skipped()).as("texts of %s.json that break the limits or contain codes", code).isZero());
	}
}
