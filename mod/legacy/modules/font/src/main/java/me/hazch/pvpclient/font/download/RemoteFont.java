package me.hazch.pvpclient.font.download;

import java.net.URI;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * A font on jsDelivr's copy of Fontsource: the regular Latin file of one version, and the only content accepted for
 * it. Moving to another version means taking its hash again.
 *
 * @param id     the family's name on Fontsource
 * @param sha256 of the file, in lower case hex
 */
public record RemoteFont(String id, String version, String sha256) {

	private static final String CDN = "https://cdn.jsdelivr.net/fontsource/fonts/";
	private static final String FILE = "/latin-400-normal.ttf";

	public URI address() {
		return URI.create(CDN + id + "@" + version + FILE);
	}

	/** The name it is saved under. */
	public String fileName() {
		return id + "-" + version + ".ttf";
	}

	boolean matches(byte[] data) {
		return sha256.equals(sha256Of(data));
	}

	static String sha256Of(byte[] data) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("Every Java has SHA-256", e);
		}
	}
}
