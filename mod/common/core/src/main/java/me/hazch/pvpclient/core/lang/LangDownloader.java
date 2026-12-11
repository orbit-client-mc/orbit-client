package me.hazch.pvpclient.core.lang;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

/**
 * Downloads {@code <code>.json} from one fixed folder. The request says nothing about the player but the language.
 * Redirects are refused, so the address compiled into the client is the only host ever asked. Public because each
 * Minecraft version keeps its own {@code PublishedLang} (its address and cache folder) in another jar.
 */
public final class LangDownloader {

	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
	private static final Duration READ_TIMEOUT = Duration.ofSeconds(20);
	private static final String USER_AGENT = "PvPClient";
	private static final int OK = 200;
	private static final int NOT_FOUND = 404;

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
		HttpURLConnection connection = (HttpURLConnection) folder.resolve(code + ".json").toURL().openConnection();
		connection.setConnectTimeout((int) CONNECT_TIMEOUT.toMillis());
		connection.setReadTimeout((int) timeout.toMillis());
		connection.setInstanceFollowRedirects(false);
		connection.setUseCaches(false);
		connection.setRequestProperty("User-Agent", USER_AGENT);
		try {
			int status = connection.getResponseCode();
			if (status == NOT_FOUND) {
				return Optional.empty();
			}
			if (status != OK) {
				throw new IOException("The language folder answered HTTP " + status + " for " + code);
			}
			try (InputStream in = connection.getInputStream()) {
				return Optional.of(readBounded(in));
			}
		} finally {
			connection.disconnect();
		}
	}

	/** Counted while reading, whatever size was announced. */
	public static byte[] readBounded(InputStream in) throws IOException {
		byte[] data = in.readNBytes(LangFile.MAX_BYTES + 1);
		if (data.length > LangFile.MAX_BYTES) {
			throw new IOException("A language file is over the limit of " + LangFile.MAX_BYTES + " bytes");
		}
		return data;
	}

	private static URI requireHttps(URI folder) {
		Objects.requireNonNull(folder, "folder");
		if (!"https".equalsIgnoreCase(folder.getScheme())) {
			throw new IllegalArgumentException("The language folder address must be https: " + folder);
		}
		return folder;
	}
}
