package me.hazch.pvpclient.visual.shaderpack.source;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** A shader pack unpacked in a folder. Symbolic links that point outside the folder are not followed. */
public final class DirectoryPackSource implements PackSource {

	private final Path root;
	private final String name;
	private final long maxEntryBytes;

	public DirectoryPackSource(Path directory) throws IOException {
		this(directory, MAX_ENTRY_BYTES);
	}

	DirectoryPackSource(Path directory, long maxEntryBytes) throws IOException {
		this.root = directory.toRealPath();
		// The name the player sees, not that of a link's target, so it matches PackDiscovery's.
		Path fileName = directory.getFileName() != null ? directory.getFileName() : root.getFileName();
		this.name = fileName != null ? fileName.toString() : "pack";
		this.maxEntryBytes = maxEntryBytes;
	}

	@Override
	public String name() {
		return name;
	}

	@Override
	public boolean exists(String path) {
		return resolveFile(path).isPresent();
	}

	@Override
	public Optional<byte[]> readBytes(String path, long maxBytes) {
		Optional<Path> file = resolveFile(path);
		if (file.isEmpty()) {
			return Optional.empty();
		}
		long limit = Math.min(maxBytes, maxEntryBytes);
		// The read itself is capped, so a file that grows after it was found cannot exhaust memory.
		try (InputStream in = Files.newInputStream(file.get())) {
			byte[] bytes = in.readNBytes((int) Math.min(limit + 1, Integer.MAX_VALUE - 8));
			if (bytes.length > limit) {
				throw new PackException("Pack file is too big: " + path);
			}
			return Optional.of(bytes);
		} catch (IOException e) {
			throw new PackException("Cannot read pack file " + path, e);
		}
	}

	@Override
	public List<String> list(String directory) {
		Optional<Path> folder = resolveFolder(directory);
		if (folder.isEmpty()) {
			return List.of();
		}
		try (Stream<Path> children = Files.list(folder.get())) {
			return children.filter(Files::isRegularFile)
				.map(child -> child.getFileName().toString())
				.sorted()
				.toList();
		} catch (IOException e) {
			throw new PackException("Cannot list pack folder " + directory, e);
		}
	}

	@Override
	public void close() {
		// A folder holds no open resources.
	}

	private Optional<Path> resolveFile(String path) {
		return PackPath.normalize(path).flatMap(this::insideRoot).filter(Files::isRegularFile);
	}

	private Optional<Path> resolveFolder(String directory) {
		if (directory == null || directory.isEmpty()) {
			return Optional.of(root);
		}
		return PackPath.normalize(directory).flatMap(this::insideRoot).filter(Files::isDirectory);
	}

	/** The real path of {@code relative} if it exists and stays inside the pack after following links. */
	private Optional<Path> insideRoot(String relative) {
		try {
			Path real = root.resolve(relative).toRealPath();
			return real.startsWith(root) ? Optional.of(real) : Optional.empty();
		} catch (IOException | InvalidPathException missingOrUnusable) {
			return Optional.empty();
		}
	}
}
