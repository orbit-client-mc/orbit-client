package me.hazch.pvpclient.font.download;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashSet;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;

import me.hazch.pvpclient.core.config.JsonFiles;
import me.hazch.pvpclient.core.download.BoundedDownload;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The downloaded fonts on disk. Nothing is downloaded until a font is asked for. A download only reaches the disk in
 * {@link #collect()}, so between two calls to it {@link #load} always answers the same: the game reads the font page
 * twice and both reads must agree. Client thread only; the download itself runs elsewhere.
 */
public final class FontStore {

	/** What gets a font's bytes. */
	interface Source {
		byte[] get(RemoteFont font) throws IOException;
	}

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Font");
	/** The offered files are under 100 KB. */
	private static final int MAX_BYTES = 1 << 20;
	private static final Duration READ_TIMEOUT = Duration.ofSeconds(30);

	/** @param data null when the download failed */
	private record Result(RemoteFont font, byte[] data) {
	}

	private final Path folder;
	private final Source source;
	private final Executor executor;
	private final Set<RemoteFont> underWay = new HashSet<>();
	private final Queue<Result> finished = new ConcurrentLinkedQueue<>();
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
		if (saved.isEmpty() && underWay.add(font)) {
			executor.execute(() -> fetch(font));
		}
		return saved;
	}

	/** Saves what has been downloaded since the last call. */
	public void collect() {
		for (Result result = finished.poll(); result != null; result = finished.poll()) {
			underWay.remove(result.font());
			if (result.data() == null) {
				continue;
			}
			try {
				JsonFiles.writeAtomically(folder.resolve(result.font().fileName()), result.data());
				arrivals++;
			} catch (IOException e) {
				LOGGER.error("Could not save the font {}", result.font().id(), e);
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
		try {
			byte[] got = source.get(font);
			if (font.matches(got)) {
				data = got;
			} else {
				LOGGER.error("The download of the font {} is not the expected file; discarded", font.id());
			}
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Could not download the font {}", font.id(), e);
		} finally {
			finished.add(new Result(font, data));
		}
	}

	private static byte[] download(RemoteFont font) throws IOException {
		return BoundedDownload.fetch(font.address(), MAX_BYTES, READ_TIMEOUT)
			.orElseThrow(() -> new IOException("No such file: " + font.address()));
	}
}
