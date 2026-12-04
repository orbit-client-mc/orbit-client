package me.hazch.pvpclient.visual.shaderpack.source;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/** Finds the shader packs in the {@code shaderpacks} folder: unpacked folders with a {@code shaders} folder, and zips. */
public final class PackDiscovery {

	private PackDiscovery() {
	}

	/**
	 * A pack on disk.
	 *
	 * @param name the folder name, or the file name with {@code .zip}
	 * @param path where it is
	 * @param zip  whether it is a zip file
	 */
	public record Entry(String name, Path path, boolean zip) {
	}

	/** Every pack in {@code shaderpacks}, sorted by name ignoring case; none if the folder does not exist. */
	public static List<Entry> list(Path shaderpacks) throws IOException {
		if (!Files.isDirectory(shaderpacks)) {
			return List.of();
		}
		try (Stream<Path> children = Files.list(shaderpacks)) {
			return children
				.filter(PackDiscovery::isPack)
				.map(path -> new Entry(path.getFileName().toString(), path, Files.isRegularFile(path)))
				.sorted(Comparator.comparing(entry -> entry.name().toLowerCase(Locale.ROOT)))
				.toList();
		}
	}

	/** The pack called {@code name}, ignoring case, with or without {@code .zip}. */
	public static Optional<Entry> find(Path shaderpacks, String name) throws IOException {
		return list(shaderpacks).stream()
			.filter(candidate -> candidate.name().equalsIgnoreCase(name) || candidate.name().equalsIgnoreCase(name + ".zip"))
			.findFirst();
	}

	public static PackSource open(Entry entry) throws IOException {
		return entry.zip() ? new ZipPackSource(entry.path()) : new DirectoryPackSource(entry.path());
	}

	private static boolean isPack(Path path) {
		if (Files.isDirectory(path)) {
			return Files.isDirectory(path.resolve(PackPath.SHADERS));
		}
		return Files.isRegularFile(path) && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip");
	}
}
