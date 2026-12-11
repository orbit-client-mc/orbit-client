package me.hazch.pvpclient.cosmetics.fetch;

import java.util.Objects;

/** The two files as they came, byte for byte: the signature only matches those. Not copied: never modified. */
public record SignedList(byte[] list, byte[] signature) {

	public SignedList {
		Objects.requireNonNull(list, "list");
		Objects.requireNonNull(signature, "signature");
	}
}
