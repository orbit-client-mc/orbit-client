package me.hazch.pvpclient.performance.meshing;

import java.util.BitSet;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/**
 * Per-thread scratch for the vanilla block renderer while chunk builder threads mesh chunks. Vanilla creates a
 * new {@link BlockPos} for every neighbour it looks at (about 15 per face for smooth lighting) and a new
 * {@link BitSet} per block; here each call site writes into a mutable position it owns instead.
 *
 * <p>Rules that keep this equivalent to vanilla: a position handed out is only read until its call site asks
 * again (none of these call sites keep a neighbour position), sites that can be live at the same time never
 * share a slot, and the ambient occlusion face takes distinct slots from a ring that is reset per face.
 */
public final class MeshScratch {

	/** Ambient occlusion computes at most 15 neighbour positions per face. */
	static final int RING_SIZE = 16;

	private static final ThreadLocal<MeshScratch> LOCAL = ThreadLocal.withInitial(MeshScratch::new);

	private final BlockPos.Mutable[] ring = new BlockPos.Mutable[RING_SIZE];
	private int next;
	private final BlockPos.Mutable faceNeighbour = new BlockPos.Mutable();
	private final BlockPos.Mutable quadNeighbour = new BlockPos.Mutable();
	private final BlockPos.Mutable lightNeighbour = new BlockPos.Mutable();
	private final BitSet shapeState = new BitSet(3);

	MeshScratch() {
		for (int i = 0; i < RING_SIZE; i++) {
			ring[i] = new BlockPos.Mutable();
		}
	}

	public static MeshScratch get() {
		return LOCAL.get();
	}

	/** Start of one ambient occlusion face: its earlier positions are no longer read. */
	public void resetRing() {
		next = 0;
	}

	/** A neighbour for the ambient occlusion face, distinct from every other one taken since {@link #resetRing()}. */
	public BlockPos ringOffset(BlockPos from, Direction direction) {
		BlockPos.Mutable slot = ring[next];
		next = (next + 1) % RING_SIZE;
		return offset(slot, from, direction);
	}

	/** The neighbour a block face is culled and lit against. */
	public BlockPos faceOffset(BlockPos from, Direction direction) {
		return offset(faceNeighbour, from, direction);
	}

	/** The neighbour a single quad takes its light from. */
	public BlockPos quadOffset(BlockPos from, Direction direction) {
		return offset(quadNeighbour, from, direction);
	}

	/** The neighbour a light lookup reads for blocks that use their neighbours' light (slabs, stairs). */
	public BlockPos lightOffset(BlockPos from, Direction direction) {
		return offset(lightNeighbour, from, direction);
	}

	/** Cleared, as vanilla's {@code new BitSet(3)} would be. */
	public BitSet shapeState() {
		shapeState.clear();
		return shapeState;
	}

	private static BlockPos offset(BlockPos.Mutable into, BlockPos from, Direction direction) {
		return into.set(from.getX() + direction.getOffsetX(), from.getY() + direction.getOffsetY(),
			from.getZ() + direction.getOffsetZ());
	}
}
