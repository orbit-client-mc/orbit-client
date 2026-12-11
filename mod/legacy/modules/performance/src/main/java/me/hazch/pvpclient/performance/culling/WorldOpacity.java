package me.hazch.pvpclient.performance.culling;

import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;

/**
 * Opaque-cube lookups against the client world. An entity's rays all start at the eye and walk out through the same
 * few chunks, so those are kept in a small table (by the low bits of their coordinates) instead of hashing into the
 * chunk map again for every ray. Missing chunks read as air (never hide anything). Render thread only; {@link #reset}
 * before each query so an unloaded chunk is never reused.
 */
final class WorldOpacity implements OcclusionCuller.Opacity {

	private static final int WORLD_HEIGHT = 256;
	private static final int SLOT_BITS = 2;
	private static final int SLOT_MASK = (1 << SLOT_BITS) - 1;
	private static final int SLOTS = 1 << (SLOT_BITS * 2);

	private World world;
	private final WorldChunk[] chunks = new WorldChunk[SLOTS];
	private final int[] chunkXs = new int[SLOTS];
	private final int[] chunkZs = new int[SLOTS];

	void reset(World world) {
		this.world = world;
		java.util.Arrays.fill(chunks, null);
	}

	@Override
	public boolean isOpaque(int x, int y, int z) {
		if (y < 0 || y >= WORLD_HEIGHT) {
			return false;
		}
		int cx = x >> 4;
		int cz = z >> 4;
		int slot = (cx & SLOT_MASK) | (cz & SLOT_MASK) << SLOT_BITS;
		WorldChunk chunk = chunks[slot];
		if (chunk == null || chunkXs[slot] != cx || chunkZs[slot] != cz) {
			chunk = world.getChunkAt(cx, cz);
			chunks[slot] = chunk;
			chunkXs[slot] = cx;
			chunkZs[slot] = cz;
		}
		return chunk.getBlock(x, y, z).isOpaque();
	}
}
