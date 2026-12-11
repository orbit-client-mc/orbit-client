package me.hazch.pvpclient.visual.terrain;

/**
 * The shader-pack id of the block whose quads the chunk mesher is writing right now. Each mesher thread builds one chunk
 * section at a time and writes a block's quads right after drawing it, so a value kept per thread is always the block of
 * the quad being encoded. {@link #NONE} (0) is "no mapped block", which is what {@code mc_Entity} is for any block the
 * pack's {@code block.properties} does not list.
 */
public final class PackBlockContext {

	public static final int NONE = 0;
	private static final int MAX_ID = 0xFFFF;

	private static final ThreadLocal<int[]> CURRENT = ThreadLocal.withInitial(() -> new int[1]);

	private PackBlockContext() {
	}

	/** Called by the mesher hook before each block's quads are written. Ids outside 0..65535 are treated as unmapped. */
	public static void set(int id) {
		CURRENT.get()[0] = id < 0 || id > MAX_ID ? NONE : id;
	}

	public static int current() {
		return CURRENT.get()[0];
	}

	/** Called when a section is done so a stale id never leaks into the next one. */
	public static void clear() {
		CURRENT.get()[0] = NONE;
	}
}
