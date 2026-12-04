package me.hazch.pvpclient.font;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/** The folder where the player puts a font of their own. */
final class UserFonts {

	private UserFonts() {
	}

	/** The first {@code .ttf} or {@code .otf} file of {@code folder}, by name. */
	static Optional<Path> first(Path folder) throws IOException {
		if (!Files.isDirectory(folder)) {
			return Optional.empty();
		}
		try (Stream<Path> files = Files.list(folder)) {
			return files.filter(Files::isRegularFile)
				.filter(UserFonts::isFont)
				.min((a, b) -> name(a).compareTo(name(b)));
		}
	}

	private static boolean isFont(Path file) {
		return name(file).endsWith(".ttf") || name(file).endsWith(".otf");
	}

	private static String name(Path file) {
		return file.getFileName().toString().toLowerCase(Locale.ROOT);
	}
}
