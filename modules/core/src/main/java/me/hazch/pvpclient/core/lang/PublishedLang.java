package me.hazch.pvpclient.core.lang;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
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
 * The texts of the repository's {@code lang/1.8.9} folder: the copy built into the jar, and the current one on the
 * {@code main} branch, so an edit merged on GitHub reaches released clients the next time they start. A download
 * is kept in {@code config/pvpclient-lang} for runs without network.
 *
 * <p>Released clients keep {@link #ADDRESS} for good and refuse redirects, so neither the repository nor the
 * folder may move.
 */
public final class PublishedLang implements LangSource {

	/** The https folder holding {@code <code>.json}, ending in {@code /}. */
	static final String ADDRESS = "https://raw.githubusercontent.com/orbit-client-mc/orbit-client/main/lang/1.8.9/";

	/** Where the build puts the folder inside the jar. */
	static final String BUNDLED_FOLDER = "/pvpclient-lang/";

	static final String CACHE_FOLDER = "pvpclient-lang";

	private final Path cache;
	private final LangDownloader downloader;
	private final Executor background;
	private final Logger logger;

	private PublishedLang(Path cache, LangDownloader downloader, Executor background, Logger logger) {
		this.cache = Objects.requireNonNull(cache, "cache");
		this.downloader = Objects.requireNonNull(downloader, "downloader");
		this.background = Objects.requireNonNull(background, "background");
		this.logger = Objects.requireNonNull(logger, "logger");
	}

	/** @param configDir the game's config folder; the downloads are kept in a folder of it */
	public static PublishedLang create(Path configDir, Logger logger) {
		ExecutorService background = Executors.newSingleThreadExecutor(task -> {
			Thread thread = new Thread(task, "PvPClient language download");
			thread.setDaemon(true);
			return thread;
		});
		return new PublishedLang(configDir.resolve(CACHE_FOLDER), new LangDownloader(URI.create(ADDRESS)), background,
			logger);
	}

	/**
	 * Only the copy in the jar, for development: there {@code lang/1.8.9} is edited locally, and the copy on
	 * {@code main} (or one saved from it) would hide the edits.
	 */
	public static LangSource bundledOnly(Logger logger) {
		Objects.requireNonNull(logger, "logger");
		return new LangSource() {
			@Override
			public Map<String, String> bundled(String code) {
				return readBundled(code, logger);
			}

			@Override
			public Map<String, String> saved(String code) {
				return Map.of();
			}

			@Override
			public void refresh(String code, Consumer<Map<String, String>> onFresh) {
				// Nothing is downloaded in development.
			}
		};
	}

	/** For tests: a local server and work done on the calling thread. */
	static PublishedLang forTest(Path cache, LangDownloader downloader, Executor background, Logger logger) {
		return new PublishedLang(cache, downloader, background, logger);
	}

	@Override
	public Map<String, String> bundled(String code) {
		return readBundled(code, logger);
	}

	private static Map<String, String> readBundled(String code, Logger logger) {
		try (InputStream in = PublishedLang.class.getResourceAsStream(BUNDLED_FOLDER + code + ".json")) {
			if (in == null) {
				return Map.of();
			}
			return read(LangDownloader.readBounded(in), "built-in " + code, logger);
		} catch (IOException e) {
			logger.warn("Could not read the built-in texts for {}", code, e);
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
			return read(LangDownloader.readBounded(in), "saved " + code, logger);
		} catch (IOException e) {
			logger.warn("Ignoring the saved texts for {} ({})", code, e.getMessage());
			return Map.of();
		}
	}

	@Override
	public void refresh(String code, Consumer<Map<String, String>> onFresh) {
		try {
			background.execute(() -> download(code, onFresh));
		} catch (RejectedExecutionException e) {
			logger.warn("Could not ask for the texts for {}", code, e);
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
			Map<String, String> texts = read(file.get(), "downloaded " + code, logger);
			JsonFiles.writeAtomically(savedFile(code), file.get());
			onFresh.accept(texts);
		} catch (IOException e) {
			// Offline, or a broken edit on main: the saved and built-in texts stay.
			logger.warn("Could not update the texts for {} ({})", code, e.getMessage());
		} catch (RuntimeException e) {
			logger.error("Updating the texts for {} failed", code, e);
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
