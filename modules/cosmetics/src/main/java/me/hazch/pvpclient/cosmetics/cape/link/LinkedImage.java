package me.hazch.pvpclient.cosmetics.cape.link;

/**
 * A downloaded image, still undecoded.
 *
 * @param data      what was downloaded; the caller must not change it
 * @param extension what its first bytes say it is: {@code png}, {@code jpg} or {@code gif}
 */
public record LinkedImage(byte[] data, String extension) {
}
