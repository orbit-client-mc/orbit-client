package me.hazch.pvpclient;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import me.hazch.pvpclient.core.lang.LangFile;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.ModuleRegistry;

/** The modules the client ships and its language files, as the tests over texts see them. */
final class BuiltInModules {

	/** The tests run in {@code modern}; the texts live at the root of the repository. */
	static final Path LANG_FOLDER = Path.of("..", "..", "lang", "26.3");
	static final Path UI_FOLDER = LANG_FOLDER.resolve("ui");
	private static final Path SOURCES = Path.of("src", "main", "java");
	private static final Path SHARED = Path.of("..", "common");
	private static final Path BUILD_FILE = Path.of("build.gradle.kts");
	private static final Pattern NESTED_PROJECT =
		Pattern.compile("include\\(\"me\\.hazch\\.pvpclient\\.common:(\\w+)\"\\)");
	private static final Path MANIFEST = Path.of("src", "main", "resources", "fabric.mod.json");
	/** Languages whose files must have every text; others may be partial and fall back to English. */
	static final List<String> COMPLETE_LANGUAGES = List.of("es", "en");

	private BuiltInModules() {
	}

	/** Every class fabric.mod.json lists as a client module, as the game would find them. */
	static List<ClientModule> load() throws Exception {
		List<ClientModule> modules = new ArrayList<>();
		for (String className : entrypoints()) {
			modules.add((ClientModule) Class.forName(className).getDeclaredConstructor().newInstance());
		}
		assertThat(modules).as("built-in modules").isNotEmpty();
		return modules;
	}

	/** The Java sources this client ships: its own, then those of the {@code common/} projects it nests. */
	static List<Path> sourceFolders() throws IOException {
		List<Path> sources = new ArrayList<>();
		sources.add(SOURCES);
		Matcher nested = NESTED_PROJECT.matcher(Files.readString(BUILD_FILE));
		while (nested.find()) {
			sources.add(SHARED.resolve(nested.group(1)).resolve(SOURCES));
		}
		return sources;
	}

	private static List<String> entrypoints() throws IOException {
		try (Reader reader = Files.newBufferedReader(MANIFEST)) {
			JsonObject entrypoints = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("entrypoints");
			if (entrypoints == null || !entrypoints.has(ModuleRegistry.ENTRYPOINT)) {
				return List.of();
			}
			List<String> names = new ArrayList<>();
			entrypoints.getAsJsonArray(ModuleRegistry.ENTRYPOINT).forEach(name -> names.add(name.getAsString()));
			return names;
		}
	}

	/** The {@code <code>.json} files of {@code folder}, by code. */
	static Map<String, LangFile> languageFiles(Path folder) throws IOException {
		Map<String, LangFile> files = new TreeMap<>();
		try (Stream<Path> paths = Files.list(folder)) {
			for (Path path : paths.filter(path -> path.toString().endsWith(".json")).toList()) {
				String code = path.getFileName().toString().replace(".json", "");
				files.put(code, LangFile.parse(Files.readAllBytes(path)));
			}
		}
		return files;
	}
}
