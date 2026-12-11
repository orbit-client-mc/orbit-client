package me.hazch.pvpclient.cosmetics.list;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;

/** Throwaway keys and signatures for tests. */
public final class TestKeys {

	private static final int RAW_KEY_BYTES = 32;

	private TestKeys() {
	}

	public static KeyPair newKey() {
		try {
			return KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

	public static String raw(KeyPair key) {
		byte[] encoded = key.getPublic().getEncoded();
		return Base64.getEncoder().encodeToString(
			Arrays.copyOfRange(encoded, encoded.length - RAW_KEY_BYTES, encoded.length));
	}

	public static BadgeListReader readerTrusting(String name, KeyPair key) {
		return new BadgeListReader(TrustedKeys.of(Map.of(name, raw(key))));
	}

	public static String signature(String name, KeyPair key, byte[] data) {
		try {
			Signature signer = Signature.getInstance("Ed25519");
			signer.initSign(key.getPrivate());
			signer.update(data);
			return "{\"key\":\"" + name + "\",\"sig\":\"" + Base64.getEncoder().encodeToString(signer.sign()) + "\"}";
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

	public static byte[] signatures(String name, KeyPair key, byte[] data) {
		return ("[" + signature(name, key, data) + "]").getBytes(StandardCharsets.UTF_8);
	}
}
