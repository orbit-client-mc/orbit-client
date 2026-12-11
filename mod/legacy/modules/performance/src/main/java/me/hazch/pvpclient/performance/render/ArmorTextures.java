package me.hazch.pvpclient.performance.render;

import java.util.function.Function;

/**
 * Vanilla builds the armor texture path with two {@code String.format} calls for every armor piece of every
 * entity on every frame, only to look it up in a cache. The path only depends on the tier, the layer and the
 * optional overlay, so it is built once per combination. Render thread only.
 */
public final class ArmorTextures<T> {

	private static final String OVERLAY = "overlay";

	private final Function<String, T> factory;
	private final Object[] cache;

	/** @param tierCount number of armor tiers; tiers are addressed by ordinal */
	public ArmorTextures(int tierCount, Function<String, T> factory) {
		this.factory = factory;
		this.cache = new Object[tierCount * 4];
	}

	/** @return the texture, or {@code null} for a type this cache does not cover (vanilla then handles it) */
	@SuppressWarnings("unchecked")
	public T get(int tierOrdinal, String tierKey, boolean innerModel, String type) {
		if (type != null && !OVERLAY.equals(type) || tierOrdinal < 0 || tierOrdinal * 4 >= cache.length) {
			return null;
		}
		int slot = tierOrdinal * 4 + (innerModel ? 2 : 0) + (type == null ? 0 : 1);
		Object texture = cache[slot];
		if (texture == null) {
			texture = factory.apply(path(tierKey, innerModel, type));
			cache[slot] = texture;
		}
		return (T) texture;
	}

	/** Same string as vanilla's {@code AbstractArmorLayer#getArmorTexture}. */
	static String path(String tierKey, boolean innerModel, String type) {
		return "textures/models/armor/" + tierKey + "_layer_" + (innerModel ? 2 : 1) + (type == null ? "" : "_" + type) + ".png";
	}
}
