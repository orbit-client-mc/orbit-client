package me.hazch.pvpclient.cosmetics.list;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;

/** The Ed25519 public keys a list may be signed with, by name. */
public final class TrustedKeys {

	private static final int RAW_BYTES = 32;
	/** What goes before the 32 bytes of a raw Ed25519 key to make the X.509 form Java reads. */
	private static final byte[] X509_PREFIX = HexFormat.of().parseHex("302a300506032b6570032100");

	private final Map<String, PublicKey> keys;

	private TrustedKeys(Map<String, PublicKey> keys) {
		this.keys = Map.copyOf(keys);
	}

	/** From name to the base64 of the raw key, as {@code BadgeSign keygen} prints it. */
	public static TrustedKeys of(Map<String, String> rawBase64ByName) {
		Map<String, PublicKey> keys = new HashMap<>();
		rawBase64ByName.forEach((name, raw) -> keys.put(name, decode(raw)));
		return new TrustedKeys(keys);
	}

	public boolean isEmpty() {
		return keys.isEmpty();
	}

	Optional<PublicKey> named(String name) {
		return Optional.ofNullable(keys.get(name));
	}

	private static PublicKey decode(String rawBase64) {
		byte[] raw = Base64.getDecoder().decode(rawBase64);
		if (raw.length != RAW_BYTES) {
			throw new IllegalArgumentException("An Ed25519 public key is " + RAW_BYTES + " bytes, not " + raw.length);
		}
		byte[] encoded = new byte[X509_PREFIX.length + raw.length];
		System.arraycopy(X509_PREFIX, 0, encoded, 0, X509_PREFIX.length);
		System.arraycopy(raw, 0, encoded, X509_PREFIX.length, raw.length);
		try {
			return KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(encoded));
		} catch (GeneralSecurityException e) {
			throw new IllegalArgumentException("Not an Ed25519 public key", e);
		}
	}
}
