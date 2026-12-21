package me.hazch.pvpclient.window;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import me.hazch.pvpclient.core.config.JsonFiles;
import org.apache.logging.log4j.Logger;

/**
 * The file that keeps the {@link WindowState} between runs. It is apart from {@code pvpclient.json} on purpose:
 * profiles swap everything in there, and the window is not part of a profile.
 */
public final class WindowStateFile {

	private static final String WIDTH = "width";
	private static final String HEIGHT = "height";
	private static final String MAXIMIZED = "maximized";

	private WindowStateFile() {
	}

	/** Empty when nothing usable was saved. */
	public static Optional<WindowState> read(Path file, Logger logger) {
		JsonObject root = JsonFiles.readObject(file, logger);
		if (!isNumber(root.get(WIDTH)) || !isNumber(root.get(HEIGHT))) {
			return Optional.empty();
		}
		JsonElement maximized = root.get(MAXIMIZED);
		boolean isMaximized = maximized != null && maximized.isJsonPrimitive() && maximized.getAsBoolean();
		return Optional.of(new WindowState(root.get(WIDTH).getAsInt(), root.get(HEIGHT).getAsInt(), isMaximized));
	}

	public static void write(Path file, WindowState state, Logger logger) {
		JsonObject root = new JsonObject();
		root.addProperty(WIDTH, state.width());
		root.addProperty(HEIGHT, state.height());
		root.addProperty(MAXIMIZED, state.maximized());
		try {
			JsonFiles.writeAtomically(file, root.toString());
		} catch (IOException e) {
			logger.error("Could not save {}", file, e);
		}
	}

	private static boolean isNumber(JsonElement value) {
		return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber();
	}
}
