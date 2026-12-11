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
import java.util.stream.Stream;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import me.hazch.pvpclient.core.lang.LangFile;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.ModuleRegistry;

/** The modules the client ships and its language files, as the tests over texts see them. */
final class BuiltInModules {

	static final Path LANG_FOLDER = Path.of("..", "..", "lang", "1.8.9");
	static final Path UI_FOLDER = LANG_FOLDER.resolve("ui");
	/** Languages whose files must have every text; others may be partial and fall back to English. */
	static final List<String> COMPLETE_LANGUAGES = List.of("es", "en");

	private BuiltInModules() {
	}

	/** Every class each module's fabric.mod.json lists as a client module, as the game would find them. */
	static List<ClientModule> load() throws Exception {
		List<ClientModule> modules = new ArrayList<>();
		for (Path folder : moduleFolders()) {
			Path manifest = folder.resolve("src/main/resources/fabric.mod.json");
			if (!Files.isRegularFile(manifest)) {
				continue;
			}
			for (String className : entrypoints(manifest)) {
				modules.add((ClientModule) Class.forName(className).getDeclaredConstructor().newInstance());
			}
		}
		assertThat(modules).as("built-in modules").isNotEmpty();
		return modules;
	}

	static List<Path> moduleFolders() throws IOException {
		try (Stream<Path> folders = Files.list(Path.of("modules"))) {
			return folders.filter(Files::isDirectory).sorted().toList();
		}
	}

	/** The Java sources this client ships: each module's, then the shared code's in {@code common/}. */
	static List<Path> sourceFolders() throws IOException {
		List<Path> sources = new ArrayList<>();
		for (Path module : moduleFolders()) {
			sources.add(module.resolve("src/main/java"));
		}
		try (Stream<Path> shared = Files.list(Path.of("..", "common"))) {
			shared.map(project -> project.resolve("src/main/java")).filter(Files::isDirectory).sorted()
				.forEach(sources::add);
		}
		return sources;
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
