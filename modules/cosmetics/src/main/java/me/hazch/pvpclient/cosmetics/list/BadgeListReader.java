package me.hazch.pvpclient.cosmetics.list;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.PublicKey;
import java.security.Signature;
import java.util.Base64;
import java.util.Objects;
import java.util.Optional;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

/**
 * Turns the downloaded bytes into a {@link BadgeList}, trusting nothing about them: sizes are checked, then the
 * signature over the exact bytes, and only a list one of the {@link TrustedKeys} signed is parsed.
 * {@code list.json.sig} is {@code [{"key":"k1","sig":"<base64>"}]}; one good signature is enough.
 */
public final class BadgeListReader {

	public static final int MAX_LIST_BYTES = 512 * 1024;
	public static final int MAX_SIGNATURE_BYTES = 4 * 1024;
	private static final int MAX_SIGNATURES = 8;

	private final TrustedKeys keys;

	public BadgeListReader(TrustedKeys keys) {
		this.keys = Objects.requireNonNull(keys, "keys");
	}

	/**
	 * @param minSequence the sequence of the list already held; an older list, replayed, is rejected
	 * @throws RejectedListException when the list must not be used
	 */
	public BadgeList read(byte[] list, byte[] signatures, long minSequence) {
		if (list.length > MAX_LIST_BYTES || signatures.length > MAX_SIGNATURE_BYTES) {
			throw new RejectedListException("the list or its signature is too big");
		}
		if (!isSigned(list, signatures)) {
			throw new RejectedListException("no trusted key signed this list");
		}
		BadgeList parsed = BadgeListParser.parse(list);
		if (parsed.sequence() < minSequence) {
			throw new RejectedListException("the list is older than the one already held");
		}
		return parsed;
	}

	/** At most {@link #MAX_SIGNATURE_BYTES} are read here, so skipping unknown fields is safe. */
	private boolean isSigned(byte[] list, byte[] signatures) {
		String json = new String(signatures, StandardCharsets.UTF_8);
		try (JsonReader reader = new JsonReader(new StringReader(json))) {
			boolean isSigned = false;
			int count = 0;
			reader.beginArray();
			while (reader.hasNext()) {
				if (++count > MAX_SIGNATURES) {
					return false;
				}
				isSigned |= verifiesNext(reader, list);
			}
			reader.endArray();
			return isSigned && reader.peek() == JsonToken.END_DOCUMENT;
		} catch (IOException | IllegalStateException | NumberFormatException e) {
			return false;
		}
	}

	private boolean verifiesNext(JsonReader reader, byte[] list) throws IOException {
		String name = null;
		String signature = null;
		reader.beginObject();
		while (reader.hasNext()) {
			switch (reader.nextName()) {
				case "key" -> name = reader.nextString();
				case "sig" -> signature = reader.nextString();
				default -> reader.skipValue();
			}
		}
		reader.endObject();
		Optional<PublicKey> key = name == null ? Optional.empty() : keys.named(name);
		return key.isPresent() && signature != null && verifies(key.get(), list, signature);
	}

	private static boolean verifies(PublicKey key, byte[] list, String signature) {
		try {
			Signature verifier = Signature.getInstance("Ed25519");
			verifier.initVerify(key);
			verifier.update(list);
			return verifier.verify(Base64.getDecoder().decode(signature));
		} catch (GeneralSecurityException | IllegalArgumentException e) {
			// A signature that cannot even be read is simply not a good one.
			return false;
		}
	}
}
