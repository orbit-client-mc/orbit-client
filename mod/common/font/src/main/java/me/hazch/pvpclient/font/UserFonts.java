package me.hazch.pvpclient.font;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

import me.hazch.pvpclient.font.download.Sfnt;

/** The folder where the player puts a font of their own. */
public final class UserFonts {

	/** Larger than any font a player would pick, CJK ones included; the file is read whole into memory. */
	public static final int MAX_BYTES = 32 << 20;

	private UserFonts() {
	}

	/** The first {@code .ttf} or {@code .otf} file of {@code folder}, by name. */
	public static Optional<Path> first(Path folder) throws IOException {
		if (!Files.isDirectory(folder)) {
			return Optional.empty();
		}
		try (Stream<Path> files = Files.list(folder)) {
			return files.filter(Files::isRegularFile)
				.filter(UserFonts::isFont)
				.min((a, b) -> name(a).compareTo(name(b)));
		}
	}

	/**
	 * The bytes of {@code file}, read like anything from outside: only a file that really lies inside {@code folder}
	 * (links followed), is not too big and has the header of a font.
	 *
	 * @return empty when the file is not one of those
	 */
	public static Optional<byte[]> read(Path folder, Path file) throws IOException {
		if (!Files.isRegularFile(file) || !isInside(folder, file) || Files.size(file) > MAX_BYTES) {
			return Optional.empty();
		}
		byte[] data = Files.readAllBytes(file);
		return Sfnt.looksValid(data) ? Optional.of(data) : Optional.empty();
	}

	/** Whether the existing {@code file} is in {@code folder} once both are resolved: no {@code ..}, no link out. */
	static boolean isInside(Path folder, Path file) throws IOException {
		if (!file.toAbsolutePath().normalize().startsWith(folder.toAbsolutePath().normalize())) {
			return false;
		}
		return file.toRealPath().startsWith(folder.toRealPath());
	}

	private static boolean isFont(Path file) {
		return name(file).endsWith(".ttf") || name(file).endsWith(".otf");
	}

	private static String name(Path file) {
		return file.getFileName().toString().toLowerCase(Locale.ROOT);
	}
}
