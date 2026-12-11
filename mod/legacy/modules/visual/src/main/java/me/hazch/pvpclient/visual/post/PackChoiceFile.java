package me.hazch.pvpclient.visual.post;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;
import java.util.Properties;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The shader pack the player chose, kept between sessions in a small file in the game folder. The name in it is untrusted (anyone can
 * edit the file): it is only ever compared with the names of the packs that are in the {@code shaderpacks} folder, never used as a path.
 */
final class PackChoiceFile {

	static final String FILE_NAME = "pvpclient-shaderpack.properties";
	/** Far more than a file that holds one name can need; a larger one is not read. */
	static final int MAX_BYTES = 4096;
	static final int MAX_NAME_LENGTH = 255;
	private static final String KEY = "shaderPack";
	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Visual");

	private final Path file;

	PackChoiceFile(Path gameDir) {
		this.file = gameDir.resolve(FILE_NAME);
	}

	/**
	 * The saved name, or empty when there is none or the file is not what this class writes (said in the log). Never throws: a broken
	 * file must not keep the game from starting.
	 */
	Optional<String> read() {
		try {
			if (!Files.isRegularFile(file)) {
				return Optional.empty();
			}
			if (Files.size(file) > MAX_BYTES) {
				LOGGER.warn("Ignoring {}: it is larger than {} bytes", file, MAX_BYTES);
				return Optional.empty();
			}
			Properties properties = new Properties();
			try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
				properties.load(reader);
			}
			return validName(properties.getProperty(KEY));
		} catch (IOException | IllegalArgumentException e) {
			LOGGER.warn("Could not read {}; starting without a saved shader pack", file, e);
			return Optional.empty();
		}
	}

	/** Saves {@code name}, or forgets the choice for {@code null}. The old file stays whole if writing fails. */
	void write(String name) throws IOException {
		if (name == null) {
			Files.deleteIfExists(file);
			return;
		}
		if (validName(name).isEmpty()) {
			throw new IllegalArgumentException("Not a name that can be saved: " + name);
		}
		Properties properties = new Properties();
		properties.setProperty(KEY, name);
		Path temporary = file.resolveSibling(FILE_NAME + ".tmp");
		try (Writer writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
			properties.store(writer, null);
		}
		try {
			Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} catch (AtomicMoveNotSupportedException e) {
			Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	/** The pack to start with: the Java option {@code -Dpvpclient.shaderpack} when there is one, otherwise the one that was saved. */
	static String startupChoice(String javaOption, Optional<String> saved) {
		Optional<String> fromOption = validName(javaOption);
		return fromOption.orElseGet(() -> saved.orElse(null));
	}

	/** The name without surrounding blanks, or empty when it is missing, blank, too long or holds a control character. */
	static Optional<String> validName(String name) {
		if (name == null) {
			return Optional.empty();
		}
		String stripped = name.strip();
		if (stripped.isEmpty() || stripped.length() > MAX_NAME_LENGTH || stripped.chars().anyMatch(Character::isISOControl)) {
			return Optional.empty();
		}
		return Optional.of(stripped);
	}
}
