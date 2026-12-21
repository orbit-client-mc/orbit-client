package me.hazch.pvpclient.auth.store;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Objects;
import java.util.Optional;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import me.hazch.pvpclient.auth.msa.AuthException;
import me.hazch.pvpclient.core.config.StrictJson;

/**
 * The Microsoft refresh token, so the browser login is only needed once. Stored as plain JSON in the
 * user's profile directory (outside the game folder and the repo); it is a credential, never log it.
 */
public final class RefreshTokenStore {

	private static final String KEY = "refreshToken";
	/** Microsoft's refresh tokens are a few KB; a bigger file is not one this client wrote. */
	static final long MAX_FILE_BYTES = 64 * 1024;
	/** The file is one flat object. */
	private static final int MAX_JSON_DEPTH = 4;

	private final Path file;

	public RefreshTokenStore(Path file) {
		this.file = Objects.requireNonNull(file, "file");
	}

	public Optional<String> read() {
		if (!Files.isRegularFile(file)) {
			return Optional.empty();
		}
		try {
			if (Files.size(file) > MAX_FILE_BYTES) {
				return Optional.empty();
			}
			JsonObject json = StrictJson.parse(Files.readString(file, StandardCharsets.UTF_8), MAX_JSON_DEPTH)
				.getAsJsonObject();
			return json.has(KEY) && json.get(KEY).isJsonPrimitive() ? Optional.of(json.get(KEY).getAsString()) : Optional.empty();
		} catch (IOException | JsonParseException | IllegalStateException e) {
			return Optional.empty();
		}
	}

	public void clear() throws AuthException {
		try {
			Files.deleteIfExists(file);
		} catch (IOException e) {
			throw new AuthException("Could not remove the saved login " + file, e);
		}
	}

	public void write(String refreshToken) throws AuthException {
		JsonObject json = new JsonObject();
		json.addProperty(KEY, Objects.requireNonNull(refreshToken, "refreshToken"));
		try {
			Path parent = file.toAbsolutePath().getParent();
			Files.createDirectories(parent);
			Path temp = Files.createTempFile(parent, file.getFileName().toString(), ".tmp");
			try {
				Files.writeString(temp, json.toString(), StandardCharsets.UTF_8);
				try {
					Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
				} catch (AtomicMoveNotSupportedException e) {
					Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
				}
			} finally {
				Files.deleteIfExists(temp);
			}
		} catch (IOException e) {
			throw new AuthException("Could not save the login to " + file, e);
		}
	}
}
