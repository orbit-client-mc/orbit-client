package me.hazch.pvpclient.font.catalog;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Optional;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import me.hazch.pvpclient.core.config.JsonFiles;
import me.hazch.pvpclient.font.download.RemoteFont;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** The catalog font the player chose, kept in its own small file beside the fonts. The file is read as untrusted. */
public final class FontSelection {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Font");
	private static final String ID = "id";

	private final Path file;
	private volatile String id;

	public FontSelection(Path file) {
		this.file = file;
		this.id = read(file);
	}

	public Optional<String> id() {
		return Optional.ofNullable(id);
	}

	/**
	 * Remembers {@code chosen} for this session and writes it down.
	 *
	 * @throws IOException when it could not be written; it still holds until the game closes
	 */
	public void save(String chosen) throws IOException {
		if (!RemoteFont.isValidId(chosen)) {
			throw new IllegalArgumentException("Not a font id: " + chosen);
		}
		id = chosen;
		JsonObject root = new JsonObject();
		root.addProperty(ID, chosen);
		JsonFiles.writeAtomically(file, root.toString().getBytes(StandardCharsets.UTF_8));
	}

	private static String read(Path file) {
		JsonElement value = JsonFiles.readObject(file, LOGGER).get(ID);
		boolean isText = value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString();
		return isText && RemoteFont.isValidId(value.getAsString()) ? value.getAsString() : null;
	}
}
