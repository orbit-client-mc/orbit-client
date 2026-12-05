package me.hazch.pvpclient.core.lang;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Consumer;

import me.hazch.pvpclient.core.config.JsonFiles;
import org.apache.logging.log4j.Logger;

/**
 * The texts of one folder of the repository's {@code lang/26.1.2}: the copy built into the jar, and the current one on
 * the {@code main} branch, so an edit merged on GitHub reaches released clients the next time they start. A download
 * is kept in {@code config/pvpclient-lang-26} for runs without network; the 1.8.9 client keeps its own in
 * {@code config/pvpclient-lang}.
 *
 * <p>Released clients keep {@link #ADDRESS} and the folders for good and refuse redirects, so neither the repository
 * nor the folders may move once a client that reads them is released.
 */
public final class PublishedLang implements LangSource {

	/** The folders, each holding {@code <code>.json}. */
	public enum Folder {
		/** Names and descriptions of the module cards. */
		CARDS(""),
		/** Every other text of the client: settings, keys, screens, HUD and messages. */
		UI("ui/");

		private final String path;

		Folder(String path) {
			this.path = path;
		}

		public String path() {
			return path;
		}
	}

	/** The https folder holding the folders, ending in {@code /}. */
	static final String ADDRESS = "https://raw.githubusercontent.com/orbit-client-mc/orbit-client/main/lang/26.1.2/";

	/** Where the build puts {@code lang/26.1.2} inside the jar. */
	static final String BUNDLED_FOLDER = "/pvpclient-lang/";

	/** Not the 1.8.9 client's folder: both may share a config folder, and their texts differ. */
	static final String CACHE_FOLDER = "pvpclient-lang-26";

	private final Folder folder;
	private final Path cache;
	private final LangDownloader downloader;
	private final Executor background;
	private final Logger logger;

	private PublishedLang(Folder folder, Path cache, LangDownloader downloader, Executor background, Logger logger) {
		this.folder = Objects.requireNonNull(folder, "folder");
		this.cache = Objects.requireNonNull(cache, "cache");
		this.downloader = Objects.requireNonNull(downloader, "downloader");
		this.background = Objects.requireNonNull(background, "background");
		this.logger = Objects.requireNonNull(logger, "logger");
	}

	/**
	 * One source per folder, sharing one download thread.
	 *
	 * @param configDir the game's config folder; the downloads are kept in a folder of it
	 */
	public static List<LangSource> create(Path configDir, Logger logger) {
		ExecutorService background = Executors.newSingleThreadExecutor(task -> {
			Thread thread = new Thread(task, "PvPClient language download");
			thread.setDaemon(true);
			return thread;
		});
		return Arrays.stream(Folder.values())
			.<LangSource>map(folder -> new PublishedLang(folder, configDir.resolve(CACHE_FOLDER).resolve(folder.path()),
				new LangDownloader(URI.create(ADDRESS + folder.path())), background, logger))
			.toList();
	}

	/**
	 * Only the copies in the jar, for development: there {@code lang/26.1.2} is edited locally, and the copies on
	 * {@code main} (or ones saved from them) would hide the edits.
	 */
	public static List<LangSource> bundledOnly(Logger logger) {
		Objects.requireNonNull(logger, "logger");
		return Arrays.stream(Folder.values()).<LangSource>map(folder -> new LangSource() {
			@Override
			public Map<String, String> bundled(String code) {
				return readBundled(folder, code, logger);
			}

			@Override
			public Map<String, String> saved(String code) {
				return Map.of();
			}

			@Override
			public void refresh(String code, Consumer<Map<String, String>> onFresh) {
				// Nothing is downloaded in development.
			}
		}).toList();
	}

	/** For tests: a local server and work done on the calling thread. */
	static PublishedLang forTest(Folder folder, Path cache, LangDownloader downloader, Executor background,
			Logger logger) {
		return new PublishedLang(folder, cache, downloader, background, logger);
	}

	@Override
	public Map<String, String> bundled(String code) {
		return readBundled(folder, code, logger);
	}

	private static Map<String, String> readBundled(Folder folder, String code, Logger logger) {
		String what = "built-in " + folder.path() + code;
		try (InputStream in = PublishedLang.class.getResourceAsStream(BUNDLED_FOLDER + folder.path() + code
			+ ".json")) {
			if (in == null) {
				return Map.of();
			}
			return read(LangDownloader.readBounded(in), what, logger);
		} catch (IOException e) {
			logger.warn("Could not read the {} texts", what, e);
			return Map.of();
		}
	}

	@Override
	public Map<String, String> saved(String code) {
		Path file = savedFile(code);
		if (!Files.isRegularFile(file)) {
			return Map.of();
		}
		try (InputStream in = Files.newInputStream(file)) {
			return read(LangDownloader.readBounded(in), "saved " + folder.path() + code, logger);
		} catch (IOException e) {
			logger.warn("Ignoring the saved texts for {}{} ({})", folder.path(), code, e.getMessage());
			return Map.of();
		}
	}

	@Override
	public void refresh(String code, Consumer<Map<String, String>> onFresh) {
		try {
			background.execute(() -> download(code, onFresh));
		} catch (RejectedExecutionException e) {
			logger.warn("Could not ask for the texts for {}{}", folder.path(), code, e);
		}
	}

	private void download(String code, Consumer<Map<String, String>> onFresh) {
		try {
			Optional<byte[]> file = downloader.fetch(code);
			if (file.isEmpty()) {
				Files.deleteIfExists(savedFile(code));
				onFresh.accept(Map.of());
				return;
			}
			Map<String, String> texts = read(file.get(), "downloaded " + folder.path() + code, logger);
			JsonFiles.writeAtomically(savedFile(code), file.get());
			onFresh.accept(texts);
		} catch (IOException e) {
			// Offline, or a broken edit on main: the saved and built-in texts stay.
			logger.warn("Could not update the texts for {}{} ({})", folder.path(), code, e.getMessage());
		} catch (RuntimeException e) {
			logger.error("Updating the texts for {}{} failed", folder.path(), code, e);
		}
	}

	private static Map<String, String> read(byte[] json, String what, Logger logger) throws IOException {
		LangFile file = LangFile.parse(json);
		if (file.skipped() > 0) {
			logger.warn("Skipped {} texts of the {} language file that break its rules", file.skipped(), what);
		}
		return file.entries();
	}

	private Path savedFile(String code) {
		return cache.resolve(code + ".json");
	}
}
