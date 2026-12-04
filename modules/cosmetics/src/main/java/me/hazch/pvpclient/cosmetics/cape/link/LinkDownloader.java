package me.hazch.pvpclient.cosmetics.cape.link;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import me.hazch.pvpclient.cosmetics.cape.CapeImageReader;
import me.hazch.pvpclient.cosmetics.cape.CapeRejectedException;

/**
 * Downloads the image behind a link the player pasted: the image itself, or the one a trusted site's page names. Only
 * addresses the {@link LinkRules} allow are asked for, redirects included; sizes and time are limited while reading;
 * nothing is decoded here. The request carries no cookies and says nothing about the player or the client. Blocks: not
 * for the render thread.
 */
public final class LinkDownloader {

	static final int MAX_REDIRECTS = 3;
	/** As much of a page as is read: the image is named near its start. */
	static final int PAGE_BYTES = 1 << 20;
	private static final Duration TIMEOUT = Duration.ofSeconds(15);
	private static final Duration DEADLINE = Duration.ofSeconds(60);
	/** What most programs say they are. */
	private static final String USER_AGENT = "Mozilla/5.0";
	/** Sites that also have the image as WebP, which cannot be read, send another kind when not offered it. */
	private static final String ACCEPT_IMAGES = "image/gif,image/png,image/jpeg";
	/** Only for sites with pages: Tenor's image server answers whoever takes HTML with a page around the image. */
	private static final String ACCEPT_PAGES = "text/html," + ACCEPT_IMAGES + ";q=0.9";
	private static final int BLOCK = 1 << 16;
	private static final int OK = 200;
	private static final Set<Integer> REDIRECTS = Set.of(301, 302, 303, 307, 308);
	private static final byte[] PNG_START = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10};
	private static final byte[] JPEG_START = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
	private static final byte[] GIF87_START = {'G', 'I', 'F', '8', '7', 'a'};
	private static final byte[] GIF89_START = {'G', 'I', 'F', '8', '9', 'a'};

	private static final String TOO_LONG = "la descarga tardó demasiado";
	/** Hangs up on a request that is still going at the deadline, whatever it is waiting for. */
	private static final ScheduledExecutorService WATCHDOG = watchdog();

	private final LinkRules rules;
	private final Duration timeout;
	private final Duration deadline;

	public LinkDownloader() {
		this(LinkRules.TRUSTED, TIMEOUT, DEADLINE);
	}

	/**
	 * @param timeout  for connecting, and for each wait for more data
	 * @param deadline for everything one link takes
	 */
	LinkDownloader(LinkRules rules, Duration timeout, Duration deadline) {
		this.rules = Objects.requireNonNull(rules, "rules");
		this.timeout = Objects.requireNonNull(timeout, "timeout");
		this.deadline = Objects.requireNonNull(deadline, "deadline");
	}

	public LinkedImage download(String link) throws CapeRejectedException {
		URI address = rules.parse(link);
		long until = System.nanoTime() + deadline.toNanos();
		try {
			Answer answer = get(address, until);
			if (answer.page() == null) {
				return image(answer.body());
			}
			URI named = imageNamedBy(answer.page())
				.orElseThrow(() -> new CapeRejectedException("la página no ofrece una imagen que se pueda usar"));
			Answer second = get(named, until);
			if (second.page() != null) {
				throw new CapeRejectedException("la página lleva a otra página, no a una imagen");
			}
			return image(second.body());
		} catch (IOException e) {
			throw new CapeRejectedException(isPast(until)
				? TOO_LONG : "no se pudo descargar; revisa el enlace y tu conexión", e);
		}
	}

	private static boolean isPast(long until) {
		return System.nanoTime() - until >= 0;
	}

	private static ScheduledExecutorService watchdog() {
		ScheduledThreadPoolExecutor executor = new ScheduledThreadPoolExecutor(1, task -> {
			Thread thread = new Thread(task, "PvPClient cape link deadline");
			thread.setDaemon(true);
			return thread;
		});
		executor.setRemoveOnCancelPolicy(true);
		return executor;
	}

	/** Either a page's text or the bytes of anything else. */
	private record Answer(String page, byte[] body) {
	}

	private Answer get(URI address, long until) throws IOException, CapeRejectedException {
		URI current = address;
		for (int redirects = 0; redirects <= MAX_REDIRECTS; redirects++) {
			HttpURLConnection connection = (HttpURLConnection) current.toURL().openConnection();
			connection.setConnectTimeout((int) timeout.toMillis());
			connection.setReadTimeout((int) timeout.toMillis());
			connection.setInstanceFollowRedirects(false);
			connection.setUseCaches(false);
			connection.setRequestProperty("User-Agent", USER_AGENT);
			connection.setRequestProperty("Accept", rules.isPage(current) ? ACCEPT_PAGES : ACCEPT_IMAGES);
			ScheduledFuture<?> hangUp = WATCHDOG.schedule(connection::disconnect, until - System.nanoTime(),
				TimeUnit.NANOSECONDS);
			try {
				int status = connection.getResponseCode();
				// Hung up on while waiting, the answer reads as nonsense.
				if (isPast(until)) {
					throw new CapeRejectedException(TOO_LONG);
				}
				if (REDIRECTS.contains(status)) {
					current = rules.require(redirected(current, connection.getHeaderField("Location")));
					continue;
				}
				if (status != OK) {
					throw new CapeRejectedException("el sitio respondió con el error " + status);
				}
				String type = String.valueOf(connection.getContentType()).toLowerCase(Locale.ROOT);
				try (InputStream in = connection.getInputStream()) {
					if (rules.isPage(current) && type.startsWith("text/html")) {
						return new Answer(new String(read(in, PAGE_BYTES, until).data(), StandardCharsets.UTF_8), null);
					}
					Read body = read(in, (int) CapeImageReader.MAX_FILE_BYTES, until);
					if (!body.isWhole()) {
						throw new CapeRejectedException("la imagen pesa más de 20 MB");
					}
					return new Answer(null, body.data());
				}
			} finally {
				hangUp.cancel(false);
				// Not kept for reuse: what is left of a long answer is dropped with it.
				connection.disconnect();
			}
		}
		throw new CapeRejectedException("el enlace redirige demasiadas veces");
	}

	private static URI redirected(URI from, String location) throws CapeRejectedException {
		if (location == null) {
			throw new CapeRejectedException("el sitio redirige a ninguna parte");
		}
		try {
			return from.resolve(location);
		} catch (IllegalArgumentException e) {
			throw new CapeRejectedException("el sitio redirige a una dirección que no es válida", e);
		}
	}

	/** @param isWhole false when there was more than the limit, which was left unread */
	private record Read(byte[] data, boolean isWhole) {
	}

	private static Read read(InputStream in, int limit, long until) throws IOException, CapeRejectedException {
		ByteArrayOutputStream data = new ByteArrayOutputStream();
		byte[] block = new byte[BLOCK];
		while (true) {
			// Checked between waits: each is limited too, but a trickle would never run out of those.
			if (System.nanoTime() - until > 0) {
				throw new CapeRejectedException(TOO_LONG);
			}
			int count = in.read(block);
			if (count < 0) {
				return new Read(data.toByteArray(), true);
			}
			if (data.size() + count > limit) {
				data.write(block, 0, limit - data.size());
				return new Read(data.toByteArray(), false);
			}
			data.write(block, 0, count);
		}
	}

	/** The first GIF the page names on a trusted media site, or else the first still image. */
	private Optional<URI> imageNamedBy(String page) {
		List<URI> usable = OgImages.in(page).stream().flatMap(image -> usable(image).stream()).toList();
		return usable.stream().filter(address -> pathEndsWith(address, ".gif")).findFirst()
			.or(() -> usable.stream()
				.filter(address -> pathEndsWith(address, ".png") || pathEndsWith(address, ".jpg")
					|| pathEndsWith(address, ".jpeg"))
				.findFirst());
	}

	/** The address a page gives, if it is one to be followed; a page may name anything. */
	private Optional<URI> usable(String image) {
		try {
			URI address = rules.parse(image);
			return rules.isMedia(address) ? Optional.of(address) : Optional.empty();
		} catch (CapeRejectedException e) {
			return Optional.empty();
		}
	}

	private static boolean pathEndsWith(URI address, String ending) {
		return String.valueOf(address.getPath()).toLowerCase(Locale.ROOT).endsWith(ending);
	}

	private static LinkedImage image(byte[] data) throws CapeRejectedException {
		if (startsWith(data, PNG_START)) {
			return new LinkedImage(data, "png");
		}
		if (startsWith(data, JPEG_START)) {
			return new LinkedImage(data, "jpg");
		}
		if (startsWith(data, GIF89_START) || startsWith(data, GIF87_START)) {
			return new LinkedImage(data, "gif");
		}
		throw new CapeRejectedException("el enlace no lleva a una imagen PNG, JPG o GIF");
	}

	private static boolean startsWith(byte[] data, byte[] start) {
		return data.length >= start.length && Arrays.equals(data, 0, start.length, start, 0, start.length);
	}
}
