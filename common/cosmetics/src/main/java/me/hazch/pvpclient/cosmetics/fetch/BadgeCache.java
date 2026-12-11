package me.hazch.pvpclient.cosmetics.fetch;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

import me.hazch.pvpclient.core.config.JsonFiles;

/**
 * The last accepted list, kept for when there is no network. It holds the downloaded bytes unchanged and is
 * verified again on every load, so editing it gains nothing.
 */
public final class BadgeCache {

	static final String LIST_FILE = "pvpclient-badges.json";
	static final String SIGNATURE_FILE = "pvpclient-badges.json.sig";

	private final Path folder;

	public BadgeCache(Path folder) {
		this.folder = Objects.requireNonNull(folder, "folder");
	}

	/** Empty when nothing has been saved yet. */
	Optional<SignedList> read() throws IOException {
		Path list = folder.resolve(LIST_FILE);
		Path signature = folder.resolve(SIGNATURE_FILE);
		if (!Files.exists(list) || !Files.exists(signature)) {
			return Optional.empty();
		}
		return Optional.of(Bounded.readFiles(list, signature));
	}

	/** A crash between the two writes leaves a pair that does not verify, which is ignored on the next load. */
	void write(SignedList signed) throws IOException {
		JsonFiles.writeAtomically(folder.resolve(LIST_FILE), signed.list());
		JsonFiles.writeAtomically(folder.resolve(SIGNATURE_FILE), signed.signature());
	}
}
