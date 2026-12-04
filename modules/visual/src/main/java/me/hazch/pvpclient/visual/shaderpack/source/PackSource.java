package me.hazch.pvpclient.visual.shaderpack.source;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

/** Read-only access to the files of one shader pack, a folder or a zip. Paths are relative to the pack's root. */
public interface PackSource extends AutoCloseable {

	/** The biggest file read as bytes (textures); shader sources and textures are far smaller. */
	long MAX_ENTRY_BYTES = 32L * 1024 * 1024;

	/** The biggest file read as text: a shader, properties or lang file. */
	long MAX_TEXT_BYTES = 4L * 1024 * 1024;

	/** Display name: the folder or file name. */
	String name();

	/** Whether the file exists inside the pack; false for a path that leaves it. */
	boolean exists(String path);

	/**
	 * The file's bytes; empty if it does not exist or the path leaves the pack.
	 *
	 * @throws PackException if the file is bigger than {@code maxBytes}
	 */
	Optional<byte[]> readBytes(String path, long maxBytes);

	/** Names of the files directly inside a directory ({@code ""} is the pack's root), sorted. */
	List<String> list(String directory);

	default Optional<byte[]> readBytes(String path) {
		return readBytes(path, MAX_ENTRY_BYTES);
	}

	/** The file as UTF-8 text without a byte-order mark, limited to {@link #MAX_TEXT_BYTES}. */
	default Optional<String> readText(String path) {
		return readBytes(path, MAX_TEXT_BYTES).map(PackSource::decode);
	}

	/** Lenient UTF-8: bad bytes become replacement characters, and a leading byte-order mark is dropped. */
	static String decode(byte[] bytes) {
		String text = new String(bytes, StandardCharsets.UTF_8);
		return text.startsWith("﻿") ? text.substring(1) : text;
	}

	@Override
	void close();
}
