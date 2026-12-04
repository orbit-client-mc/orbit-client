package me.hazch.pvpclient.cosmetics.fetch;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.time.Duration;
import java.util.Objects;

import me.hazch.pvpclient.cosmetics.list.BadgeListReader;

/**
 * Downloads the list and its signature from one fixed folder. The request says nothing about the player. Redirects
 * are refused, so the address compiled into the client is the only host ever asked.
 */
public final class BadgeDownloader implements BadgeSource {

	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
	private static final Duration READ_TIMEOUT = Duration.ofSeconds(30);
	private static final String USER_AGENT = "PvPClient";
	private static final int OK = 200;

	private final URI folder;
	private final Duration connectTimeout;
	private final Duration readTimeout;

	/** @param folder an https address ending in {@code /}, holding both files */
	public BadgeDownloader(URI folder) {
		this(requireFolder(requireHttps(folder)), CONNECT_TIMEOUT, READ_TIMEOUT);
	}

	/** Without the slash, resolving a file's name against the address would drop its last folder. */
	private static URI requireFolder(URI folder) {
		if (!folder.toString().endsWith("/")) {
			throw new IllegalArgumentException("The badge list address must end in /");
		}
		return folder;
	}

	private BadgeDownloader(URI folder, Duration connectTimeout, Duration readTimeout) {
		this.folder = Objects.requireNonNull(folder, "folder");
		this.connectTimeout = connectTimeout;
		this.readTimeout = readTimeout;
	}

	/** For tests against a local server. */
	static BadgeDownloader allowingAnyScheme(URI folder, Duration timeout) {
		return new BadgeDownloader(folder, timeout, timeout);
	}

	@Override
	public SignedList fetch() throws IOException {
		byte[] list = get(folder.resolve(Bounded.LIST_NAME), BadgeListReader.MAX_LIST_BYTES);
		byte[] signature = get(folder.resolve(Bounded.SIGNATURE_NAME), BadgeListReader.MAX_SIGNATURE_BYTES);
		return new SignedList(list, signature);
	}

	private byte[] get(URI address, int maxBytes) throws IOException {
		HttpURLConnection connection = (HttpURLConnection) address.toURL().openConnection();
		connection.setConnectTimeout((int) connectTimeout.toMillis());
		connection.setReadTimeout((int) readTimeout.toMillis());
		connection.setInstanceFollowRedirects(false);
		connection.setUseCaches(false);
		connection.setRequestProperty("User-Agent", USER_AGENT);
		try {
			int status = connection.getResponseCode();
			if (status != OK) {
				throw new IOException("The badge list address answered HTTP " + status);
			}
			try (InputStream in = connection.getInputStream()) {
				return Bounded.read(in, maxBytes);
			}
		} finally {
			connection.disconnect();
		}
	}

	private static URI requireHttps(URI folder) {
		if (!"https".equalsIgnoreCase(folder.getScheme())) {
			throw new IllegalArgumentException("The badge list address must be https: " + folder);
		}
		return folder;
	}
}
