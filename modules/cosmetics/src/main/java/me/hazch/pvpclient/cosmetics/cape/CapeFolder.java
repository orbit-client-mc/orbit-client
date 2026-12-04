package me.hazch.pvpclient.cosmetics.cape;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

import me.hazch.pvpclient.core.config.JsonFiles;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The folder capes come from. The image downloaded from a link has a name of its own, and is used first; the player's
 * files are never changed, and without a downloaded one the first of them by name is used.
 */
public final class CapeFolder {

	/** How the name of an image downloaded from a link starts. */
	public static final String LINK_PREFIX = "0-enlace.";
	/** What a downloaded image may be saved as. */
	private static final List<String> LINK_EXTENSIONS = List.of("png", "jpg", "gif");

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Cosmetics");

	private CapeFolder() {
	}

	public static Optional<Path> chosen(Path folder) {
		Optional<Path> linked = linked(folder);
		if (linked.isPresent() || !Files.isDirectory(folder)) {
			return linked;
		}
		try (Stream<Path> files = Files.list(folder)) {
			return files.filter(file -> isImageName(file) && Files.isRegularFile(file))
				.min(Comparator.comparing(file -> file.getFileName().toString().toLowerCase(Locale.ROOT)));
		} catch (IOException e) {
			// Changing while looked at: the next look sees how it ended up.
			return Optional.empty();
		}
	}

	/** The image downloaded from a link, if there is one; the newest if an older one could not be removed. */
	public static Optional<Path> linked(Path folder) {
		return LINK_EXTENSIONS.stream()
			.map(extension -> folder.resolve(LINK_PREFIX + extension))
			.filter(Files::isRegularFile)
			.max(Comparator.comparing(CapeFolder::modified));
	}

	/** Saves a downloaded image, whole or not at all, in place of the one before. */
	public static void saveLinked(Path folder, byte[] data, String extension) throws IOException {
		if (!LINK_EXTENSIONS.contains(extension)) {
			throw new IllegalArgumentException("Not an image extension: " + extension);
		}
		Path saved = folder.resolve(LINK_PREFIX + extension);
		JsonFiles.writeAtomically(saved, data);
		for (String other : LINK_EXTENSIONS) {
			if (!other.equals(extension)) {
				removeOlder(folder.resolve(LINK_PREFIX + other));
			}
		}
	}

	/** One left behind does no harm: the newest is the one used. */
	private static void removeOlder(Path file) {
		try {
			Files.deleteIfExists(file);
		} catch (IOException e) {
			LOGGER.warn("Could not remove the older downloaded cape {}", file, e);
		}
	}

	public static void removeLinked(Path folder) throws IOException {
		for (String extension : LINK_EXTENSIONS) {
			Files.deleteIfExists(folder.resolve(LINK_PREFIX + extension));
		}
	}

	private static FileTime modified(Path file) {
		try {
			return Files.getLastModifiedTime(file);
		} catch (IOException e) {
			// Gone since it was seen: it loses to any that is still there.
			return FileTime.fromMillis(0);
		}
	}

	private static boolean isImageName(Path file) {
		String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
		return name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".gif");
	}
}
