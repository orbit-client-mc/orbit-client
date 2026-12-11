package me.hazch.pvpclient.core.download;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.time.Duration;
import java.util.Optional;

/**
 * One GET of one file, of a size it will not go over. Redirects are refused, so the address asked for is the only host
 * contacted, and the request says nothing about the player. Callers decide which addresses are allowed. Blocks, so
 * never on the client thread.
 */
public final class BoundedDownload {

	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
	private static final String USER_AGENT = "PvPClient";
	private static final int OK = 200;
	private static final int NOT_FOUND = 404;

	private BoundedDownload() {
	}

	/** The file's bytes, or empty when the address has no such file. */
	public static Optional<byte[]> fetch(URI address, int maxBytes, Duration readTimeout) throws IOException {
		HttpURLConnection connection = (HttpURLConnection) address.toURL().openConnection();
		connection.setConnectTimeout((int) CONNECT_TIMEOUT.toMillis());
		connection.setReadTimeout((int) readTimeout.toMillis());
		connection.setInstanceFollowRedirects(false);
		connection.setUseCaches(false);
		connection.setRequestProperty("User-Agent", USER_AGENT);
		try {
			int status = connection.getResponseCode();
			if (status == NOT_FOUND) {
				return Optional.empty();
			}
			if (status != OK) {
				throw new IOException("HTTP " + status + " from " + address);
			}
			try (InputStream in = connection.getInputStream()) {
				return Optional.of(read(in, maxBytes));
			}
		} finally {
			connection.disconnect();
		}
	}

	/** Counted while reading, whatever size was announced. */
	public static byte[] read(InputStream in, int maxBytes) throws IOException {
		byte[] data = in.readNBytes(maxBytes + 1);
		if (data.length > maxBytes) {
			throw new IOException("A file is over the limit of " + maxBytes + " bytes");
		}
		return data;
	}
}
