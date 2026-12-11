package me.hazch.pvpclient.core.lang;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

import me.hazch.pvpclient.core.download.BoundedDownload;

/**
 * Downloads {@code <code>.json} from one fixed folder (see {@link BoundedDownload}). Public because each Minecraft
 * version keeps its own {@code PublishedLang} (its address and cache folder) in another jar.
 */
public final class LangDownloader {

	private static final Duration READ_TIMEOUT = Duration.ofSeconds(20);

	private final URI folder;
	private final Duration timeout;

	/** @param folder an https address ending in {@code /} */
	public LangDownloader(URI folder) {
		this(requireHttps(folder), READ_TIMEOUT);
	}

	private LangDownloader(URI folder, Duration timeout) {
		if (!folder.toString().endsWith("/")) {
			throw new IllegalArgumentException("The language folder address must end in /");
		}
		this.folder = folder;
		this.timeout = timeout;
	}

	/** For tests against a local server. */
	static LangDownloader allowingAnyScheme(URI folder, Duration timeout) {
		return new LangDownloader(folder, timeout);
	}

	/** The file's bytes, or empty when the language has no file. */
	public Optional<byte[]> fetch(String code) throws IOException {
		if (!LangCodes.isValid(code)) {
			throw new IllegalArgumentException("Not a language code: " + code);
		}
		return BoundedDownload.fetch(folder.resolve(code + ".json"), LangFile.MAX_BYTES, timeout);
	}

	/** Counted while reading, whatever size was announced. */
	public static byte[] readBounded(InputStream in) throws IOException {
		return BoundedDownload.read(in, LangFile.MAX_BYTES);
	}

	private static URI requireHttps(URI folder) {
		Objects.requireNonNull(folder, "folder");
		if (!"https".equalsIgnoreCase(folder.getScheme())) {
			throw new IllegalArgumentException("The language folder address must be https: " + folder);
		}
		return folder;
	}
}
