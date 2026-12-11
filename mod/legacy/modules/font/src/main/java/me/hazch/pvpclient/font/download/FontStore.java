package me.hazch.pvpclient.font.download;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;

import me.hazch.pvpclient.core.config.JsonFiles;
import me.hazch.pvpclient.core.download.BoundedDownload;
import me.hazch.pvpclient.core.download.FileTooBigException;
import me.hazch.pvpclient.core.font.FontCatalog.Problem;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The downloaded fonts on disk. Nothing is downloaded until a font is asked for. A download only reaches the disk in
 * {@link #collect()}, so between two calls to it {@link #load} always answers the same: the game reads the font page
 * twice and both reads must agree. A font that could not be had keeps its {@link Problem} until it is asked for
 * again. Client thread only; the download itself runs elsewhere.
 */
public final class FontStore {

	/** What gets a font's bytes. */
	interface Source {
		byte[] get(RemoteFont font) throws IOException;
	}

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Font");
	/** The offered files are under 100 KB. */
	private static final int MAX_BYTES = 1 << 20;
	private static final String UNPINNED_SUFFIX = "-latest.ttf";
	private static final Duration READ_TIMEOUT = Duration.ofSeconds(30);

	/** @param data null when the download failed, and then {@code problem} says why */
	private record Result(RemoteFont font, byte[] data, Problem problem) {
	}

	private final Path folder;
	private final Source source;
	private final Executor executor;
	private final Set<RemoteFont> underWay = new HashSet<>();
	private final Queue<Result> finished = new ConcurrentLinkedQueue<>();
	private final Map<RemoteFont, Problem> failed = new HashMap<>();
	private final Set<RemoteFont> onDisk = new HashSet<>();
	private int arrivals;

	public FontStore(Path folder) {
		this(folder, FontStore::download,
			task -> Thread.ofVirtual().name("pvpclient-font-download").start(task));
	}

	FontStore(Path folder, Source source, Executor executor) {
		this.folder = folder;
		this.source = source;
		this.executor = executor;
	}

	/** The saved file's bytes, or empty after asking for it to be downloaded. */
	public Optional<byte[]> load(RemoteFont font) {
		Optional<byte[]> saved = saved(font);
		if (saved.isPresent()) {
			onDisk.add(font);
		} else {
			onDisk.remove(font);
			failed.remove(font);
			if (underWay.add(font)) {
				executor.execute(() -> fetch(font));
			}
		}
		return saved;
	}

	/** Whether the file is known to be saved: from the last {@link #scan} or a download that arrived since. */
	public boolean isSaved(RemoteFont font) {
		return onDisk.contains(font);
	}

	/** Looks once at the folder for catalog fonts saved in earlier sessions, so that they show as installed. */
	public void scan() {
		if (!Files.isDirectory(folder)) {
			return;
		}
		try (var files = Files.list(folder)) {
			files.map(file -> file.getFileName().toString())
				.filter(name -> name.endsWith(UNPINNED_SUFFIX))
				.map(name -> name.substring(0, name.length() - UNPINNED_SUFFIX.length()))
				.filter(RemoteFont::isValidId)
				.forEach(id -> onDisk.add(RemoteFont.unpinned(id)));
		} catch (IOException e) {
			LOGGER.warn("Could not list {}", folder, e);
		}
	}

	public boolean isUnderWay(RemoteFont font) {
		return underWay.contains(font);
	}

	/** Why {@code font} could not be had, until it is asked for again. */
	public Optional<Problem> problem(RemoteFont font) {
		return Optional.ofNullable(failed.get(font));
	}

	/** The saved file turned out not to be a font the game can draw with. */
	public void markUnusable(RemoteFont font) {
		failed.put(font, Problem.UNUSABLE);
	}

	/** Saves what has been downloaded since the last call. */
	public void collect() {
		for (Result result = finished.poll(); result != null; result = finished.poll()) {
			underWay.remove(result.font());
			if (result.data() == null) {
				failed.put(result.font(), result.problem());
				continue;
			}
			try {
				JsonFiles.writeAtomically(folder.resolve(result.font().fileName()), result.data());
				onDisk.add(result.font());
				arrivals++;
			} catch (IOException e) {
				LOGGER.error("Could not save the font {}", result.font().id(), e);
				failed.put(result.font(), Problem.DOWNLOAD);
			}
		}
	}

	/** How many fonts have been saved; a change means {@link #load} may answer differently. */
	public int arrivals() {
		return arrivals;
	}

	private Optional<byte[]> saved(RemoteFont font) {
		Path file = folder.resolve(font.fileName());
		if (!Files.isRegularFile(file)) {
			return Optional.empty();
		}
		try {
			byte[] data = Files.size(file) > MAX_BYTES ? null : Files.readAllBytes(file);
			return Optional.ofNullable(data).filter(font::matches);
		} catch (IOException e) {
			LOGGER.warn("Could not read {}", file, e);
			return Optional.empty();
		}
	}

	private void fetch(RemoteFont font) {
		byte[] data = null;
		Problem problem = Problem.DOWNLOAD;
		try {
			byte[] got = source.get(font);
			if (font.matches(got)) {
				data = got;
			} else {
				problem = Problem.UNUSABLE;
				LOGGER.error("The download of the font {} is not the expected file; discarded", font.id());
			}
		} catch (FileTooBigException e) {
			problem = Problem.TOO_BIG;
			LOGGER.warn("The font {} is too big", font.id());
		} catch (FileNotFoundException e) {
			problem = Problem.MISSING;
			LOGGER.warn("The font {} has no file to download", font.id());
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Could not download the font {}", font.id(), e);
		} finally {
			finished.add(new Result(font, data, problem));
		}
	}

	private static byte[] download(RemoteFont font) throws IOException {
		return BoundedDownload.fetch(font.address(), MAX_BYTES, READ_TIMEOUT)
			.orElseThrow(() -> new FileNotFoundException("No such file: " + font.address()));
	}
}
