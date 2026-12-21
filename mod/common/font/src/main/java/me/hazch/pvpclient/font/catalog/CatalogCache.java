package me.hazch.pvpclient.font.catalog;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import me.hazch.pvpclient.core.config.JsonFiles;
import me.hazch.pvpclient.core.font.FontCatalog.Entry;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** The last list that came from the catalog, kept so that the screen opens without waiting and works offline. */
final class CatalogCache {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Font");
	static final int MAX_BYTES = 2 << 20;

	/** @param savedAt when the list was fetched */
	record Cached(List<Entry> entries, Instant savedAt) {
	}

	private final Path file;

	CatalogCache(Path file) {
		this.file = file;
	}

	/** Read again like anything from outside: what does not parse is as if there were no cache. */
	Optional<Cached> read() {
		try {
			if (!Files.isRegularFile(file) || Files.size(file) > MAX_BYTES) {
				return Optional.empty();
			}
			List<Entry> entries = CatalogReader.parse(Files.readAllBytes(file));
			return Optional.of(new Cached(entries, Files.getLastModifiedTime(file).toInstant()));
		} catch (IOException e) {
			LOGGER.warn("Ignoring the saved font list {}", file, e);
			return Optional.empty();
		}
	}

	void write(byte[] data) throws IOException {
		JsonFiles.writeAtomically(file, data);
	}
}
