package me.hazch.pvpclient.core.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import org.apache.logging.log4j.Logger;

/**
 * Reading and writing the client's JSON files safely: a missing file reads as empty, a corrupt one is moved aside
 * to {@code <name>.corrupt-<time>}, and writes replace the file in one move so a crash never leaves half a file.
 */
public final class JsonFiles {

	private static final DateTimeFormatter BACKUP_SUFFIX = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

	private JsonFiles() {
	}

	/** The top-level object of {@code file}; empty when it is missing or unreadable (then backed up). */
	public static JsonObject readObject(Path file, Logger logger) {
		if (!Files.exists(file)) {
			return new JsonObject();
		}
		try {
			JsonElement parsed = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
			if (parsed.isJsonObject()) {
				return parsed.getAsJsonObject();
			}
			throw new JsonParseException("Top level is not an object");
		} catch (IOException | JsonParseException | IllegalStateException e) {
			backUpCorrupt(file, logger, e);
			return new JsonObject();
		}
	}

	public static void writeAtomically(Path file, String content) throws IOException {
		writeAtomically(file, content.getBytes(StandardCharsets.UTF_8));
	}

	/** The same for bytes that must reach the disk unchanged, such as signed files. */
	public static void writeAtomically(Path file, byte[] content) throws IOException {
		Path parent = file.toAbsolutePath().getParent();
		Files.createDirectories(parent);
		Path temp = Files.createTempFile(parent, file.getFileName().toString(), ".tmp");
		try {
			Files.write(temp, content);
			try {
				Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
			}
		} finally {
			Files.deleteIfExists(temp);
		}
	}

	/**
	 * Copies {@code file} to {@code <name>.<reason>-<time>}, before it is rewritten without something it held.
	 *
	 * @return false when no copy could be made, so the file should not be rewritten
	 */
	public static boolean keepCopy(Path file, String reason, Logger logger) {
		Path copy = file.resolveSibling(file.getFileName() + "." + reason + "-" + LocalDateTime.now().format(BACKUP_SUFFIX));
		try {
			Files.copy(file, copy, StandardCopyOption.REPLACE_EXISTING);
			logger.warn("Kept a copy of {} as {}", file, copy.getFileName());
			return true;
		} catch (IOException e) {
			logger.error("Could not copy {}", file, e);
			return false;
		}
	}

	private static void backUpCorrupt(Path file, Logger logger, Exception cause) {
		Path backup = file.resolveSibling(file.getFileName() + ".corrupt-" + LocalDateTime.now().format(BACKUP_SUFFIX));
		try {
			Files.move(file, backup, StandardCopyOption.REPLACE_EXISTING);
			logger.error("{} is unreadable; moved it to {} and using defaults", file, backup.getFileName(), cause);
		} catch (IOException e) {
			logger.error("{} is unreadable and could not be backed up; using defaults", file, e);
		}
	}
}
