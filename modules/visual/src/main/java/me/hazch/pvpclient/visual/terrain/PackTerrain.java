package me.hazch.pvpclient.visual.terrain;

import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.embeddedt.embeddium.impl.render.chunk.vertex.format.ChunkVertexType;

/**
 * The decisions the terrain makes for shader packs: which chunk vertex format Celeritas builds its meshes with.
 *
 * <p>The format is always the pack's, with or without a pack in use. Celeritas fixes it once, when its terrain passes are built at
 * start-up, so choosing it only while a pack is on would make a pack impossible to switch on without restarting the game. Without
 * a pack the 48 bytes of each vertex still go through Celeritas's own shaders, which read the first 28 and ignore the rest; what
 * a pack adds is worked out only while one is in use ({@link #setPackMeshes}), and the terrain is meshed again whenever that changes.
 */
public final class PackTerrain {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Visual");
	private static final AtomicBoolean announced = new AtomicBoolean();
	/**
	 * Whether the meshes carry what a pack's programs read (normal, tangent, centre of the texture coordinates, block id). True until
	 * the host has read which pack is in use, so that a pack chosen at start-up never gets meshes made without it.
	 */
	private static volatile boolean packMeshes = true;

	private PackTerrain() {
	}

	/** The vertex format for the chunk meshes: always ours (see the class comment). */
	public static ChunkVertexType vertexType(ChunkVertexType celeritasChoice) {
		if (announced.compareAndSet(false, true)) {
			LOGGER.info("Terrain meshes use the shader pack vertex format ({} bytes per vertex)", PackChunkVertex.STRIDE);
		}
		return PackChunkVertex.INSTANCE;
	}

	/** Whether the chunk meshes carry the values a pack reads. Changing it takes effect as the terrain is meshed again. */
	public static void setPackMeshes(boolean wanted) {
		packMeshes = wanted;
	}

	/** Read by every mesher thread for every block and quad. */
	public static boolean packMeshes() {
		return packMeshes;
	}
}
