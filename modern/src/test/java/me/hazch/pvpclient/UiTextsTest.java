package me.hazch.pvpclient;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.google.gson.GsonBuilder;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.hud.HudFrame;
import me.hazch.pvpclient.core.hud.HudRainbow;
import me.hazch.pvpclient.core.hud.HudTextStyle;
import me.hazch.pvpclient.core.hud.RainbowSync;
import me.hazch.pvpclient.core.lang.LangFile;
import me.hazch.pvpclient.core.lang.LangText;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureKey;
import me.hazch.pvpclient.core.module.ModuleFeature;
import me.hazch.pvpclient.core.module.Setting;
import me.hazch.pvpclient.gui.render.GlyphAtlas;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Ties {@code lang/26.3/ui} to every other text of the client: setting labels, their units and choices, key labels,
 * and the {@link LangText} constants of each {@code *Texts} catalog. The shipped languages have them all, no file
 * keeps texts that are gone, translations keep the {@code {0}} markers of the Spanish, and labels fit.
 *
 * <p>Writes the Spanish of every key to {@code build/lang/ui-fallbacks.json}, to start or check {@code es.json}.
 */
class UiTextsTest {

	private static final Pattern MARKER = Pattern.compile("\\{\\d}");
	private static final Path DUMP = Path.of("build", "lang", "ui-fallbacks.json");

	/** Every key the client looks up in the ui files, with the Spanish it declares. */
	private static final Map<String, String> expected = new TreeMap<>();
	/** Keys declared twice with different Spanish. */
	private static final List<String> conflicts = new ArrayList<>();
	private static final Set<String> labelKeys = new TreeSet<>();
	private static final List<String> strayDeclarations = new ArrayList<>();

	@BeforeAll
	static void collect() throws Exception {
		for (ClientModule module : BuiltInModules.load()) {
			for (Feature feature : module.features()) {
				feature.settings().forEach(UiTextsTest::addSetting);
				for (FeatureKey key : new ModuleFeature(module.id(), feature).keys()) {
					add(key.labelKey(), key.label());
					labelKeys.add(key.labelKey());
				}
			}
			for (HudElement element : module.hudElements()) {
				element.generalSettings().forEach(UiTextsTest::addSetting);
				element.settings().forEach(UiTextsTest::addSetting);
			}
		}
		// The rows every element's box and text share, whether or not a built-in module has an element yet.
		HudFrame.of("any", "", true).settingsWith(HudTextStyle.of("any", "", 0)).forEach(UiTextsTest::addSetting);
		for (RainbowSync sync : RainbowSync.values()) {
			HudRainbow.sharedSettings(sync).forEach(UiTextsTest::addSetting);
		}
		for (Path sources : BuiltInModules.sourceFolders()) {
			collectCatalogs(sources);
		}
		Files.createDirectories(DUMP.getParent());
		Files.writeString(DUMP, new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(expected),
			StandardCharsets.UTF_8);
	}

	private static void addSetting(Setting setting) {
		add(setting.labelKey(), setting.label());
		labelKeys.add(setting.labelKey());
		if (setting.kind() == Setting.Kind.UNIT && Setting.translatesUnit(setting.unit())) {
			add(setting.labelKey() + ".unit", setting.unit());
		}
		if (setting.kind() == Setting.Kind.CHOICE && setting.option() instanceof Option.Choice<?> choice) {
			for (Enum<?> constant : choice.type().getEnumConstants()) {
				add(setting.choiceKey(constant), setting.valueText().apply(constant));
			}
		}
	}

	/** The LangText constants of every {@code *Texts} class; {@code LangText.of} anywhere else is reported. */
	private static void collectCatalogs(Path sources) throws Exception {
		List<Path> files;
		try (Stream<Path> paths = Files.walk(sources)) {
			files = paths.filter(path -> path.toString().endsWith(".java")).toList();
		}
		for (Path file : files) {
			boolean declares = Files.readString(file, StandardCharsets.UTF_8).contains("LangText.of(");
			boolean isCatalog = file.getFileName().toString().endsWith("Texts.java");
			if (declares && !isCatalog) {
				strayDeclarations.add(file.toString());
			}
			if (isCatalog) {
				String name = sources.relativize(file).toString().replace(".java", "").replace('\\', '.').replace('/',
					'.');
				for (Field field : Class.forName(name).getDeclaredFields()) {
					if (Modifier.isStatic(field.getModifiers()) && field.getType() == LangText.class) {
						field.setAccessible(true);
						LangText text = (LangText) field.get(null);
						add(text.key(), text.fallback());
					}
				}
			}
		}
	}

	private static void add(String key, String fallback) {
		String old = expected.putIfAbsent(key, fallback);
		if (old != null && !old.equals(fallback)) {
			conflicts.add(key + ": «" + old + "» / «" + fallback + "»");
		}
	}

	private static Map<String, LangFile> files() throws IOException {
		return BuiltInModules.languageFiles(BuiltInModules.UI_FOLDER);
	}

	@Test
	void eachKeyIsDeclaredWithOneSpanishText() {
		assertThat(conflicts).as("keys declared with different texts").isEmpty();
		assertThat(strayDeclarations).as("LangText.of outside a *Texts catalog").isEmpty();
	}

	@Test
	void everyKeyCanBeWrittenInALanguageFile() {
		List<String> broken = expected.keySet().stream().filter(key -> !LangFile.isValidKey(key)).toList();
		assertThat(broken).as("keys the language files cannot hold (check the option's section and key)").isEmpty();
	}

	@Test
	void theShippedLanguagesHaveEveryText() throws IOException {
		Map<String, LangFile> files = files();

		for (String code : BuiltInModules.COMPLETE_LANGUAGES) {
			assertThat(files).as("ui language files").containsKey(code);
			Set<String> missing = new TreeSet<>(expected.keySet());
			missing.removeAll(files.get(code).entries().keySet());
			assertThat(missing).as("texts missing from ui/%s.json", code).isEmpty();
		}
	}

	@Test
	void noFileKeepsTextsThatAreGone() throws IOException {
		files().forEach((code, file) -> {
			Set<String> orphans = new TreeSet<>(file.entries().keySet());
			orphans.removeAll(expected.keySet());
			assertThat(orphans).as("texts in ui/%s.json the client no longer has", code).isEmpty();
		});
	}

	@Test
	void everyTextFollowsTheRules() throws IOException {
		files().forEach((code, file) ->
			assertThat(file.skipped()).as("texts of ui/%s.json that break the limits or contain codes", code).isZero());
	}

	@Test
	void translationsKeepTheMarkers() throws IOException {
		files().forEach((code, file) -> file.entries().forEach((key, text) -> {
			String spanish = expected.get(key);
			if (spanish != null) {
				assertThat(markers(text)).as("markers of %s in ui/%s.json", key, code).isEqualTo(markers(spanish));
			}
		}));
	}

	@Test
	void labelsFitTheirRow() throws IOException {
		files().forEach((code, file) -> labelKeys.forEach(key -> {
			String text = file.entries().get(key);
			if (text != null) {
				assertThat(text.length()).as("length of %s in ui/%s.json", key,
					code).isLessThanOrEqualTo(Setting.MAX_LABEL);
			}
		}));
	}

	@Test
	void everyCharacterHasAGlyph() throws IOException {
		List<String> missing = new ArrayList<>();
		for (Path folder : List.of(BuiltInModules.LANG_FOLDER, BuiltInModules.UI_FOLDER)) {
			BuiltInModules.languageFiles(folder).forEach((code, file) -> file.entries().forEach((key,
				text) -> text.chars()
				.filter(c -> GlyphAtlas.CHARACTERS.indexOf(c) < 0)
				.forEach(c -> missing.add(code + " " + key + ": '" + (char) c + "' (U+" + Integer.toHexString(c)
					+ ")"))));
		}
		assertThat(missing).as("characters the menu font cannot draw (they show as ?)").isEmpty();
	}

	private static Set<String> markers(String text) {
		Set<String> found = new TreeSet<>();
		Matcher matcher = MARKER.matcher(text);
		while (matcher.find()) {
			found.add(matcher.group());
		}
		return found;
	}
}
