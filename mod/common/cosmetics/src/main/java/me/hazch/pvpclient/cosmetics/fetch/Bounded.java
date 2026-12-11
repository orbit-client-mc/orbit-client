package me.hazch.pvpclient.cosmetics.fetch;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import me.hazch.pvpclient.cosmetics.list.BadgeListReader;

/** Reading with a cap that is counted while reading, whatever size was announced. */
final class Bounded {

	static final String LIST_NAME = "list.json";
	static final String SIGNATURE_NAME = "list.json.sig";

	private Bounded() {
	}

	static byte[] read(InputStream in, int maxBytes) throws IOException {
		byte[] data = in.readNBytes(maxBytes + 1);
		if (data.length > maxBytes) {
			throw new IOException("A badge file is over the limit of " + maxBytes + " bytes");
		}
		return data;
	}

	static SignedList readFiles(Path list, Path signature) throws IOException {
		try (InputStream listIn = Files.newInputStream(list); InputStream signatureIn = Files.newInputStream(signature)) {
			return new SignedList(read(listIn, BadgeListReader.MAX_LIST_BYTES),
				read(signatureIn, BadgeListReader.MAX_SIGNATURE_BYTES));
		}
	}
}
