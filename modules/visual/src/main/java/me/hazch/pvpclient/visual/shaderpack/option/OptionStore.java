package me.hazch.pvpclient.visual.shaderpack.option;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import me.hazch.pvpclient.visual.shaderpack.source.PackSource;

/** Keeps each pack's option choices in {@code <shaderpacks>/<pack name>.txt}, next to the pack, as OptiFine does. */
public final class OptionStore {

	/** The file only holds a few short lines; anything bigger is not ours. */
	private static final long MAX_FILE_BYTES = 1024L * 1024;
	private static final String TEMPORARY_PREFIX = "options-";

	private OptionStore() {
	}

	/**
	 * The saved choices, or the defaults if nothing was saved. Entries that no longer fit the pack's options are dropped.
	 * Pass the name {@code PackDiscovery.Entry} gives, so the file is found again.
	 */
	public static OptionValues load(Path shaderpacks, String packName, List<ShaderOption> options) throws IOException {
		Path file = fileFor(shaderpacks, packName);
		if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
			return OptionValues.empty();
		}
		if (Files.size(file) > MAX_FILE_BYTES) {
			throw new IOException("The options file of " + packName + " is too big");
		}
		return OptionValues.parse(PackSource.decode(Files.readAllBytes(file)), options);
	}

	/** Writes the choices through a temporary file so a crash never leaves a half-written one. */
	public static void save(Path shaderpacks, String packName, OptionValues values) throws IOException {
		Path file = fileFor(shaderpacks, packName);
		Path temporary = Files.createTempFile(shaderpacks, TEMPORARY_PREFIX, ".tmp");
		try {
			Files.writeString(temporary, values.serialize(), StandardCharsets.UTF_8);
			Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} finally {
			Files.deleteIfExists(temporary);
		}
	}

	private static Path fileFor(Path shaderpacks, String packName) {
		// No separator means no way out of the folder.
		if (packName.isEmpty() || packName.contains("/") || packName.contains("\\")) {
			throw new IllegalArgumentException("Not a pack name: " + packName);
		}
		// A colon is legal in a zip's name on some systems but would address an NTFS alternate data stream here.
		String safe = packName.replace("%", "%25").replace(":", "%3A");
		return shaderpacks.resolve(safe + ".txt");
	}
}
