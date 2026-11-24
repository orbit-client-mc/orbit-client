package me.hazch.pvpclient.performance;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;

/** Options of the performance module, stored under {@code "performance"} in {@code pvpclient.json}. */
public final class PerformanceOptions {

	/** Draw each string in a few batched calls instead of one GL call per character. Off only for mod conflicts. */
	public static final Option.Bool BATCHED_TEXT = Option.bool("performance", "batchedText", true);

	/** When vsync is on, use adaptive vsync if the driver supports it (no halved FPS on drops). */
	public static final Option.Bool ADAPTIVE_VSYNC = Option.bool("performance", "adaptiveVsync", true);

	/** Skip drawing entities hidden behind opaque blocks (their name tags still show, as in vanilla). */
	public static final Option.Bool ENTITY_CULLING = Option.bool("performance", "entityCulling", true);

	/** Draw all name tags and holograms of a frame together at the end of the entity pass (needs batchedText). */
	public static final Option.Bool BATCHED_NAME_TAGS = Option.bool("performance", "batchedNameTags", true);

	/** Fancy clouds from a cached display list instead of rebuilding 128 draws every frame. Same look. */
	public static final Option.Bool CACHED_CLOUDS = Option.bool("performance", "cachedClouds", true);

	public static final List<Option<?>> ALL = List.of(BATCHED_TEXT, ADAPTIVE_VSYNC, ENTITY_CULLING, BATCHED_NAME_TAGS, CACHED_CLOUDS);

	private PerformanceOptions() {
	}
}
