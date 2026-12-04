package me.hazch.pvpclient.visual.shaderpack;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import me.hazch.pvpclient.visual.shaderpack.source.PackPath;
import me.hazch.pvpclient.visual.shaderpack.source.PackSource;

/** A shader pack held in memory, for tests. */
public final class MemoryPack implements PackSource {

	private final Map<String, String> files = new TreeMap<>();

	/** {@code entries} alternate path and text. */
	public static MemoryPack of(String... entries) {
		MemoryPack pack = new MemoryPack();
		for (int i = 0; i < entries.length; i += 2) {
			pack.files.put(entries[i], entries[i + 1]);
		}
		return pack;
	}

	@Override
	public String name() {
		return "memory";
	}

	@Override
	public boolean exists(String path) {
		return PackPath.normalize(path).map(files::containsKey).orElse(false);
	}

	@Override
	public Optional<byte[]> readBytes(String path, long maxBytes) {
		return PackPath.normalize(path).map(files::get).map(text -> text.getBytes(StandardCharsets.UTF_8));
	}

	@Override
	public List<String> list(String directory) {
		String prefix = directory.isEmpty() ? "" : directory + "/";
		return files.keySet().stream()
			.filter(path -> path.startsWith(prefix) && path.indexOf('/', prefix.length()) < 0)
			.map(path -> path.substring(prefix.length()))
			.toList();
	}

	@Override
	public void close() {
		// Nothing to release.
	}
}
