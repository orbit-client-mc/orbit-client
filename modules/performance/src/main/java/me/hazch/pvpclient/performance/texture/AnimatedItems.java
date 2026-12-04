package me.hazch.pvpclient.performance.texture;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.performance.PerformanceOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.model.block.BakedModel;
import net.minecraft.client.render.model.block.BakedQuad;
import net.minecraft.client.render.texture.TextureAtlasSprite;
import net.minecraft.util.math.Direction;
import org.lwjgl.opengl.GL11;

/**
 * Animated item textures sent to the GPU only while someone looks at them. Vanilla uploads every animated sprite on
 * every tick it changes frame; a 256x pack animates the diamond, the ingots and the ender eye at 256-512 px with all
 * their mip levels, a few MB per tick for items that are usually nowhere on screen. Here an item sprite's upload is
 * skipped while no item drawn with it was seen in the last tick, and the frame vanilla would have uploaded waits; the
 * next time an item using it is drawn, that frame goes up first. The sprite's own frame counting is untouched, so the
 * item shows exactly the frame it would have shown.
 *
 * <p>Only {@code items/} sprites with vanilla's animation code take part (never blocks, which terrain draws without
 * telling anyone, nor the clock and compass). What reads such a sprite without the item renderer, a breaking particle
 * for instance, may show an older frame of the animation while no item with it is in sight. Render thread only.
 */
public final class AnimatedItems {

	private static final String ITEMS = "items/";
	private static final TextureAtlasSprite[] NONE = new TextureAtlasSprite[0];
	private static final Direction[] FACES = Direction.values();
	private static final Map<BakedModel, TextureAtlasSprite[]> SPRITES = new IdentityHashMap<>();

	/** Atlas ticks so far; a sprite drawn in this tick or the one before keeps uploading. */
	private static int tick;
	private static TextureAtlasSprite[] candidates;
	private static float[] regions;

	private AnimatedItems() {
	}

	/** Start of the blocks atlas' animation tick, with its animated sprites. */
	public static void onAtlasTick(List<TextureAtlasSprite> animated) {
		tick++;
		if (candidates == null) {
			pickCandidates(animated);
		}
	}

	/** Whether the sprite's upload in this tick may wait. */
	public static boolean mayWait(LazySprite sprite) {
		return sprite.pvpclient$isLazy() && ClientConfig.get(PerformanceOptions.LAZY_ITEM_ANIMATIONS)
			&& sprite.pvpclient$lastDrawnTick() < tick - 1;
	}

	/**
	 * End of the atlas tick, the atlas still bound: with the option off, frames left waiting go up now, so turning it
	 * off never leaves a sprite behind until its next frame change.
	 */
	public static void afterAtlasTick() {
		if (candidates == null || ClientConfig.get(PerformanceOptions.LAZY_ITEM_ANIMATIONS)) {
			return;
		}
		for (TextureAtlasSprite sprite : candidates) {
			LazySprite lazy = (LazySprite) sprite;
			if (lazy.pvpclient$hasPending()) {
				lazy.pvpclient$uploadPending();
			}
		}
	}

	/** An item model is about to be drawn in its own colours (the pass that samples the atlas). */
	public static void drawn(BakedModel model) {
		if (candidates == null || candidates.length == 0) {
			return;
		}
		TextureAtlasSprite[] sprites = SPRITES.computeIfAbsent(model, AnimatedItems::spritesOf);
		for (TextureAtlasSprite sprite : sprites) {
			LazySprite lazy = (LazySprite) sprite;
			lazy.pvpclient$setLastDrawnTick(tick);
			if (lazy.pvpclient$hasPending()) {
				uploadIntoAtlas(lazy);
			}
		}
	}

	/** Sprites or models were rebuilt. */
	public static void clear() {
		candidates = null;
		regions = null;
		SPRITES.clear();
	}

	/**
	 * Binds the atlas with raw GL and puts back what was bound, so both GL and {@code GlStateManager}'s cache end as
	 * they were: the cache is bypassed in case it disagrees with GL at this point of the frame.
	 */
	private static void uploadIntoAtlas(LazySprite sprite) {
		int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, Minecraft.getInstance().getBlocksAtlas().getGlId());
		sprite.pvpclient$uploadPending();
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);
	}

	private static void pickCandidates(List<TextureAtlasSprite> animated) {
		List<TextureAtlasSprite> picked = new ArrayList<>();
		for (TextureAtlasSprite sprite : animated) {
			boolean lazy = sprite.getClass() == TextureAtlasSprite.class && sprite.getName().contains(ITEMS);
			((LazySprite) sprite).pvpclient$setLazy(lazy);
			if (lazy) {
				picked.add(sprite);
			}
		}
		candidates = picked.toArray(NONE);
		regions = new float[candidates.length * 4];
		for (int i = 0; i < candidates.length; i++) {
			TextureAtlasSprite sprite = candidates[i];
			regions[i * 4] = sprite.getUMin();
			regions[i * 4 + 1] = sprite.getUMax();
			regions[i * 4 + 2] = sprite.getVMin();
			regions[i * 4 + 3] = sprite.getVMax();
		}
	}

	private static TextureAtlasSprite[] spritesOf(BakedModel model) {
		List<int[]> quads = new ArrayList<>();
		for (Direction face : FACES) {
			addVertices(model.getQuads(face), quads);
		}
		addVertices(model.getQuads(), quads);
		int[] hit = SpriteRegions.sampled(regions, quads);
		if (hit.length == 0) {
			return NONE;
		}
		TextureAtlasSprite[] sprites = new TextureAtlasSprite[hit.length];
		for (int i = 0; i < hit.length; i++) {
			sprites[i] = candidates[hit[i]];
		}
		return sprites;
	}

	private static void addVertices(List<BakedQuad> quads, List<int[]> out) {
		for (int i = 0, size = quads.size(); i < size; i++) {
			out.add(quads.get(i).getVertices());
		}
	}
}
