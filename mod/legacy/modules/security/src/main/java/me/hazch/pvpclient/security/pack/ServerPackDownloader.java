package me.hazch.pvpclient.security.pack;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;

import me.hazch.pvpclient.security.SecurityTexts;

/**
 * Downloads a server resource pack. Replaces vanilla's {@code HttpUtil.downloadServerResourcePack}, which has no
 * timeouts (a server can stall the client on the download screen forever), never verifies the SHA-1 of what it
 * downloaded and sends the player's name and UUID to whatever host the server names.
 *
 * <p>The file is written to a temporary sibling and only moved into place once size and hash are verified.
 */
public final class ServerPackDownloader {

	/** Mirrors vanilla's progress screen callbacks without depending on Minecraft types. */
	public interface Progress {
		default void title(String title) {
		}

		default void stage(String stage) {
		}

		default void percent(int percent) {
		}

		default void done() {
		}
	}

	public static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
	public static final Duration READ_TIMEOUT = Duration.ofSeconds(30);

	private static final Pattern SHA1_HEX = Pattern.compile("[0-9a-f]{40}");
	private static final int BUFFER_SIZE = 8_192;
	private static final double BYTES_PER_MB = 1_000_000.0;

	private final Executor executor;
	private final Duration connectTimeout;
	private final Duration readTimeout;

	public ServerPackDownloader(Executor executor) {
		this(executor, CONNECT_TIMEOUT, READ_TIMEOUT);
	}

	ServerPackDownloader(Executor executor, Duration connectTimeout, Duration readTimeout) {
		this.executor = Objects.requireNonNull(executor, "executor");
		this.connectTimeout = Objects.requireNonNull(connectTimeout, "connectTimeout");
		this.readTimeout = Objects.requireNonNull(readTimeout, "readTimeout");
	}

	/** The hash to verify against, if the server sent a full SHA-1 (vanilla names other values "legacy"). */
	public static Optional<String> expectedSha1(String hash) {
		if (hash == null) {
			return Optional.empty();
		}
		String lower = hash.trim().toLowerCase(Locale.ROOT);
		return SHA1_HEX.matcher(lower).matches() ? Optional.of(lower) : Optional.empty();
	}

	public CompletableFuture<Void> download(URI uri, Path target, Optional<String> expectedSha1, long maxBytes,
		Progress progress, Proxy proxy, BooleanSupplier cancelled) {
		return CompletableFuture.runAsync(() -> {
			try {
				transfer(uri, target, expectedSha1, maxBytes, progress, proxy, cancelled);
			} catch (IOException e) {
				throw new CompletionException(e);
			} finally {
				progress.done();
			}
		}, executor);
	}

	private void transfer(URI uri, Path target, Optional<String> expectedSha1, long maxBytes, Progress progress,
		Proxy proxy, BooleanSupplier cancelled) throws IOException {
		String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
		if (!scheme.equals("https") && !scheme.equals("http")) {
			throw new IOException("Unsupported resource pack URL scheme: " + scheme);
		}
		progress.title(SecurityTexts.PACK_TITLE.get());
		progress.stage(SecurityTexts.PACK_REQUEST.get());

		HttpURLConnection connection = (HttpURLConnection) uri.toURL().openConnection(proxy);
		connection.setConnectTimeout((int) connectTimeout.toMillis());
		connection.setReadTimeout((int) readTimeout.toMillis());
		Path parent = target.toAbsolutePath().getParent();
		Files.createDirectories(parent);
		Path partial = Files.createTempFile(parent, target.getFileName().toString(), ".part");
		try {
			int status = connection.getResponseCode();
			if (status / 100 != 2) {
				throw new IOException("Resource pack server answered HTTP " + status);
			}
			long declared = connection.getContentLengthLong();
			if (declared > maxBytes) {
				throw new IOException("Resource pack is " + declared + " bytes, over the limit of " + maxBytes);
			}
			String megabytes = String.format(Locale.ROOT, "%.2f", Math.max(declared, 0) / BYTES_PER_MB);
			progress.stage(SecurityTexts.PACK_FILE.format(megabytes));

			String actualSha1 = copyWithLimit(connection, partial, declared, maxBytes, progress, cancelled);
			if (expectedSha1.isPresent() && !expectedSha1.get().equals(actualSha1)) {
				throw new IOException("Resource pack hash mismatch (expected " + expectedSha1.get() + ", got " + actualSha1 + ")");
			}
			Files.move(partial, target, StandardCopyOption.REPLACE_EXISTING);
		} catch (SocketTimeoutException e) {
			throw new IOException("Resource pack download timed out", e);
		} finally {
			Files.deleteIfExists(partial);
			connection.disconnect();
		}
	}

	private static String copyWithLimit(HttpURLConnection connection, Path partial, long declared, long maxBytes,
		Progress progress, BooleanSupplier cancelled) throws IOException {
		MessageDigest sha1 = newSha1();
		byte[] buffer = new byte[BUFFER_SIZE];
		long total = 0;
		try (InputStream in = connection.getInputStream(); OutputStream out = Files.newOutputStream(partial)) {
			int read;
			while ((read = in.read(buffer)) >= 0) {
				if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) {
					throw new InterruptedIOException("Resource pack download cancelled");
				}
				total += read;
				if (total > maxBytes) {
					throw new IOException("Resource pack exceeded the limit of " + maxBytes + " bytes");
				}
				sha1.update(buffer, 0, read);
				out.write(buffer, 0, read);
				if (declared > 0) {
					progress.percent((int) (total * 100 / declared));
				}
			}
		}
		return HexFormat.of().formatHex(sha1.digest());
	}

	private static MessageDigest newSha1() {
		try {
			return MessageDigest.getInstance("SHA-1");
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-1 is required by every Java runtime", e);
		}
	}
}
