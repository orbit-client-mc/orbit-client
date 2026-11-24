package me.hazch.pvpclient.performance.culling;

import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;

/**
 * Opaque-cube lookups against the client world. Rays visit neighbouring blocks, so the last chunk is kept
 * instead of hashing into the chunk map for every block. Missing chunks read as air (never hide anything).
 * Render thread only; {@link #reset} before each query so an unloaded chunk is never reused.
 */
final class WorldOpacity implements OcclusionCuller.Opacity {

	private static final int WORLD_HEIGHT = 256;

	private World world;
	private WorldChunk chunk;
	private int chunkX;
	private int chunkZ;

	void reset(World world) {
		this.world = world;
		this.chunk = null;
	}

	@Override
	public boolean isOpaque(int x, int y, int z) {
		if (y < 0 || y >= WORLD_HEIGHT) {
			return false;
		}
		int cx = x >> 4;
		int cz = z >> 4;
		if (chunk == null || cx != chunkX || cz != chunkZ) {
			chunk = world.getChunkAt(cx, cz);
			chunkX = cx;
			chunkZ = cz;
		}
		return chunk.getBlock(x, y, z).isOpaque();
	}
}
