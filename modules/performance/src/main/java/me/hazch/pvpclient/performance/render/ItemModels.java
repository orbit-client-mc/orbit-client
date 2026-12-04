package me.hazch.pvpclient.performance.render;

import java.util.BitSet;
import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.performance.PerformanceOptions;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.model.block.BakedModel;
import net.minecraft.client.render.model.block.BakedQuad;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.platform.MemoryTracker;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.client.render.vertex.DefaultVertexFormat;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3i;
import org.lwjgl.opengl.GL11;

/**
 * Item models from display lists. Vanilla rebuilds the vertices of an item model every time it is drawn and sends them to the
 * driver: the sword in every player's hand, the hotbar, the armour HUD, and again twice for the enchantment glint. Item models
 * generated from a texture have a side face for every edge pixel, so a 256x pack's sword is 548 quads (vanilla: 50) and each
 * player's held item cost ~50 us per frame. Here each model whose vertices all get one colour is compiled once per colour with exactly the vertices vanilla
 * would send, and replayed; see {@link ModelLists} for what is cached and when it is dropped. Checked on the real driver (GTX 1650
 * SUPER): depths are bit for bit the same, so the glint's equal-depth pass still lands exactly on the item; with lighting on, the
 * driver rounds some colours up to 2/255 differently for a list than for vertex arrays (a VBO does the same). Render thread only.
 */
public final class ItemModels {

	/** Enough for every item in sight with its glint; a 256x pack's list is ~100-150 KB of driver memory, so this bounds it near 30 MB. */
	private static final int MAX_LISTS = 256;
	private static final int GL_QUADS = 7;
	private static final Direction[] FACES = Direction.values();

	private static final ModelLists<BakedModel> LISTS = new ModelLists<>(MAX_LISTS, new ModelLists.Lists() {
		@Override
		public int allocate() {
			return MemoryTracker.getLists(1);
		}

		@Override
		public void delete(int id) {
			MemoryTracker.releaseList(id);
		}
	}, ItemModels::tintIndices);
	/** Vanilla makes every tint opaque before writing it. */
	private static final int OPAQUE = 0xFF000000;
	private static final int WHITE = -1;

	private ItemModels() {
	}

	/**
	 * Draws the model from its list when every one of its vertices would get the same colour: always for the glint (no stack, one
	 * colour for everything), and for an item when its tinted quads come out white, which is the case for nearly every item
	 * (generated item models mark every quad with tint index 0, and {@code Item.getColorTint} answers white unless overridden).
	 *
	 * @return false when vanilla must draw it: the option is off, or the stack really tints the model (dyed leather, potions)
	 */
	public static boolean render(BakedModel model, int color, ItemStack stack) {
		if (!ClientConfig.get(PerformanceOptions.CACHED_ITEM_MODELS)) {
			return false;
		}
		if (color == WHITE && stack != null && !tintsWhite(model, stack)) {
			return false;
		}
		int id = LISTS.lookup(model, color);
		if (id < 0) {
			id = -id;
			try {
				compile(id, model, color);
			} catch (RuntimeException e) {
				LISTS.forget(model, color);
				throw e;
			}
		}
		GlStateManager.callList(id);
		// The list's vertex colours changed the GL colour behind GlStateManager's cache.
		GlStateManager.clearColor();
		return true;
	}

	/** Whether vanilla would colour the model's tinted quads white for this stack, as its untinted ones. */
	private static boolean tintsWhite(BakedModel model, ItemStack stack) {
		int[] tints = LISTS.tintIndices(model);
		if (tints.length == 0) {
			return true;
		}
		if (GameRenderer.anaglyphEnabled) {
			return false;
		}
		Item item = stack.getItem();
		for (int tint : tints) {
			if ((item.getColorTint(stack, tint) | OPAQUE) != WHITE) {
				return false;
			}
		}
		return true;
	}

	/** Models are rebaked on a resource reload. */
	public static void clear() {
		LISTS.clear();
	}

	/** The same buffer vanilla's {@code ItemRenderer.render(BakedModel, int, ItemStack)} fills, untinted. */
	private static void compile(int id, BakedModel model, int color) {
		Tesselator tesselator = Tesselator.getInstance();
		BufferBuilder buffer = tesselator.getBuffer();
		GL11.glNewList(id, GL11.GL_COMPILE);
		try {
			buffer.begin(GL_QUADS, DefaultVertexFormat.BLOCK_NORMALS);
			for (Direction face : FACES) {
				addQuads(buffer, model.getQuads(face), color);
			}
			addQuads(buffer, model.getQuads(), color);
			tesselator.end();
		} finally {
			GL11.glEndList();
		}
	}

	private static void addQuads(BufferBuilder buffer, List<BakedQuad> quads, int color) {
		for (int i = 0, size = quads.size(); i < size; i++) {
			BakedQuad quad = quads.get(i);
			buffer.vertices(quad.getVertices());
			buffer.setQuadColor(color);
			Vec3i normal = quad.getFace().getNormal();
			buffer.postNormal(normal.getX(), normal.getY(), normal.getZ());
		}
	}

	/** The distinct tint indices of the model's tinted quads. */
	private static int[] tintIndices(BakedModel model) {
		BitSet seen = new BitSet();
		for (Direction face : FACES) {
			addTints(model.getQuads(face), seen);
		}
		addTints(model.getQuads(), seen);
		return seen.stream().toArray();
	}

	private static void addTints(List<BakedQuad> quads, BitSet seen) {
		for (int i = 0, size = quads.size(); i < size; i++) {
			BakedQuad quad = quads.get(i);
			if (quad.hasTint()) {
				seen.set(quad.getTintIndex());
			}
		}
	}
}
