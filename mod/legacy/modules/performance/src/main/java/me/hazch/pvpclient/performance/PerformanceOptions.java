package me.hazch.pvpclient.performance;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;

/** Options of the performance module, stored under {@code "performance"} in {@code pvpclient.json}. */
public final class PerformanceOptions {

	/** Draw each string in a few batched calls instead of one GL call per character. Off only for mod conflicts. */
	public static final Option.Bool BATCHED_TEXT = Option.bool("performance", "batchedText", true);

	/** Draw all visible chat lines, shadows included, in one call instead of two per line (needs batchedText). Same picture. */
	public static final Option.Bool BATCHED_CHAT = Option.bool("performance", "batchedChat", true);

	/** When vsync is on, use adaptive vsync if the driver supports it (no halved FPS on drops). */
	public static final Option.Bool ADAPTIVE_VSYNC = Option.bool("performance", "adaptiveVsync", true);

	/** Skip drawing entities hidden behind opaque blocks (their name tags still show, as in vanilla). */
	public static final Option.Bool ENTITY_CULLING = Option.bool("performance", "entityCulling", true);

	/** Draw all name tags and holograms of a frame together at the end of the entity pass (needs batchedText). */
	public static final Option.Bool BATCHED_NAME_TAGS = Option.bool("performance", "batchedNameTags", true);

	/** Fancy clouds from a cached display list instead of rebuilding 128 draws every frame. Same look. */
	public static final Option.Bool CACHED_CLOUDS = Option.bool("performance", "cachedClouds", true);

	/** Draw the quads of a block model held by an entity (item frame, TNT, falling block) in one call, not one per quad. Same picture. */
	public static final Option.Bool BATCHED_MODEL_QUADS = Option.bool("performance", "batchedModelQuads", true);

	/** Invisible, unequipped armor stands (server holograms) skip the model renderer and draw only their name tag. Same picture. */
	public static final Option.Bool LABEL_ONLY_HOLOGRAMS = Option.bool("performance", "labelOnlyHolograms", true);

	/**
	 * Item models (held items, hotbar, enchantment glint) compiled once into display lists and replayed. Same depths; on lit faces the
	 * driver may round colours up to 2/255 differently than for vertex arrays (measured on a GTX 1650 SUPER), which no one can see.
	 */
	public static final Option.Bool CACHED_ITEM_MODELS = Option.bool("performance", "cachedItemModels", true);

	/**
	 * Animated item textures (a 256x pack's diamond, ingots, ender eye) are only sent to the GPU while an item using them is drawn,
	 * and catch up to vanilla's frame before their next draw. Same picture wherever items are drawn.
	 */
	public static final Option.Bool LAZY_ITEM_ANIMATIONS = Option.bool("performance", "lazyItemAnimations", true);
	/** Players and their armour drawn in one call per model instead of one display list per part. */
	public static final Option.Bool BATCHED_HUMANOIDS = Option.bool("performance", "batchedHumanoids", true);

	public static final List<Option<?>> ALL = List.of(BATCHED_TEXT, ADAPTIVE_VSYNC, ENTITY_CULLING, BATCHED_NAME_TAGS, CACHED_CLOUDS,
		BATCHED_MODEL_QUADS, LABEL_ONLY_HOLOGRAMS, BATCHED_CHAT, CACHED_ITEM_MODELS, LAZY_ITEM_ANIMATIONS,
		BATCHED_HUMANOIDS);

	private PerformanceOptions() {
	}
}
