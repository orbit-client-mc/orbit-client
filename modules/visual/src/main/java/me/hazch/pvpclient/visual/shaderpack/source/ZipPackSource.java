package me.hazch.pvpclient.visual.shaderpack.source;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * A shader pack inside a zip. The {@code shaders} folder may be at the root of the archive or inside one wrapper
 * folder, which is what a repository's "download as zip" produces.
 */
public final class ZipPackSource implements PackSource {

	/** More files than this is not a shader pack. */
	static final int MAX_ENTRIES = 20_000;

	private final String name;
	private final ZipFile zip;
	private final Map<String, ZipEntry> entries;
	private final long maxEntryBytes;

	public ZipPackSource(Path file) throws IOException {
		this(file, MAX_ENTRY_BYTES, MAX_ENTRIES);
	}

	ZipPackSource(Path file, long maxEntryBytes) throws IOException {
		this(file, maxEntryBytes, MAX_ENTRIES);
	}

	ZipPackSource(Path file, long maxEntryBytes, int maxEntries) throws IOException {
		ZipFile opened = new ZipFile(file.toFile());
		Map<String, ZipEntry> index;
		try {
			index = index(opened, maxEntries);
		} catch (RuntimeException e) {
			try {
				opened.close();
			} catch (IOException suppressed) {
				e.addSuppressed(suppressed);
			}
			throw e;
		}
		this.name = String.valueOf(file.getFileName());
		this.zip = opened;
		this.entries = index;
		this.maxEntryBytes = maxEntryBytes;
	}

	@Override
	public String name() {
		return name;
	}

	@Override
	public boolean exists(String path) {
		return PackPath.normalize(path).map(entries::containsKey).orElse(false);
	}

	@Override
	public Optional<byte[]> readBytes(String path, long maxBytes) {
		Optional<ZipEntry> entry = PackPath.normalize(path).map(entries::get);
		if (entry.isEmpty()) {
			return Optional.empty();
		}
		long limit = Math.min(maxBytes, maxEntryBytes);
		// The declared size can lie, so the read itself is capped too.
		try (InputStream in = zip.getInputStream(entry.get())) {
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
		String prefix = directory == null || directory.isEmpty() ? "" : PackPath.normalize(directory).map(d -> d + "/").orElse(null);
		if (prefix == null) {
			return List.of();
		}
		return entries.keySet().stream()
			.filter(path -> path.startsWith(prefix) && path.indexOf('/', prefix.length()) < 0)
			.map(path -> path.substring(prefix.length()))
			.sorted()
			.toList();
	}

	@Override
	public void close() {
		try {
			zip.close();
		} catch (IOException e) {
			throw new PackException("Cannot close " + name, e);
		}
	}

	private static Map<String, ZipEntry> index(ZipFile zip, int maxEntries) {
		Map<String, ZipEntry> entries = new HashMap<>();
		Enumeration<? extends ZipEntry> all = zip.entries();
		// Every entry of the archive counts, kept or not: names that are refused or folders cost work all the same.
		int visited = 0;
		while (all.hasMoreElements()) {
			ZipEntry entry = all.nextElement();
			if (++visited > maxEntries) {
				throw new PackException("The zip has too many entries to be a shader pack");
			}
			if (!entry.isDirectory()) {
				PackPath.normalize(entry.getName()).ifPresent(path -> entries.putIfAbsent(path, entry));
			}
		}
		return withoutWrapperFolder(entries);
	}

	/** If the pack sits inside a single top-level folder, the same entries as seen from inside that folder. */
	private static Map<String, ZipEntry> withoutWrapperFolder(Map<String, ZipEntry> entries) {
		String shaders = PackPath.SHADERS + "/";
		if (entries.keySet().stream().anyMatch(path -> path.startsWith(shaders))) {
			return entries;
		}
		String wrapper = null;
		for (String path : entries.keySet()) {
			int slash = path.indexOf('/');
			if (slash < 0) {
				return entries;
			}
			String top = path.substring(0, slash);
			if (wrapper != null && !wrapper.equals(top)) {
				return entries;
			}
			wrapper = top;
		}
		if (wrapper == null) {
			return entries;
		}
		String prefix = wrapper + "/";
		if (entries.keySet().stream().noneMatch(path -> path.startsWith(prefix + shaders))) {
			return entries;
		}
		Map<String, ZipEntry> inside = new HashMap<>();
		entries.forEach((path, entry) -> inside.put(path.substring(prefix.length()), entry));
		return inside;
	}
}
