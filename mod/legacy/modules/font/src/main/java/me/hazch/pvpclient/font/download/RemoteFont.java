package me.hazch.pvpclient.font.download;

import java.net.URI;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * A font on jsDelivr's copy of Fontsource: the regular Latin file of one version. A pinned font has the hash of the
 * only content accepted for it. An unpinned one, from the catalog, is the latest version with no known hash: what
 * comes back is only checked to have the shape of a font file, so the protection is the address (https, one host, no
 * redirects) and the size limit.
 *
 * <p>The id ends up in a file name and in an address, so it is checked here, wherever it came from.
 *
 * @param id     the family's name on Fontsource: a lowercase slug
 * @param sha256 of the file, in lower case hex; empty for none
 */
public record RemoteFont(String id, String version, String sha256) {

	private static final String CDN = "https://cdn.jsdelivr.net/fontsource/fonts/";
	private static final String FILE = "/latin-400-normal.ttf";
	private static final String LATEST = "latest";
	private static final int MAX_ID = 64;
	private static final Pattern ID = Pattern.compile("[a-z0-9]+(-[a-z0-9]+)*");
	private static final Pattern VERSION = Pattern.compile("\\d+\\.\\d+\\.\\d+|latest");
	private static final Pattern HASH = Pattern.compile("[0-9a-f]{64}");

	public RemoteFont {
		if (!isValidId(id) || !VERSION.matcher(Objects.requireNonNull(version, "version")).matches()
				|| !(Objects.requireNonNull(sha256, "sha256").isEmpty() || HASH.matcher(sha256).matches())) {
			throw new IllegalArgumentException("Not a font of the catalog: " + id + " " + version);
		}
	}

	public static boolean isValidId(String id) {
		return id != null && id.length() <= MAX_ID && ID.matcher(id).matches();
	}

	/** The latest version of a font of the catalog, with no hash to compare. */
	public static RemoteFont unpinned(String id) {
		return new RemoteFont(id, LATEST, "");
	}

	public boolean isPinned() {
		return !sha256.isEmpty();
	}

	public URI address() {
		return URI.create(CDN + id + "@" + version + FILE);
	}

	/** The name it is saved under. */
	public String fileName() {
		return id + "-" + version + ".ttf";
	}

	boolean matches(byte[] data) {
		return isPinned() ? sha256.equals(sha256Of(data)) : Sfnt.looksValid(data);
	}

	static String sha256Of(byte[] data) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("Every Java has SHA-256", e);
		}
	}
}
