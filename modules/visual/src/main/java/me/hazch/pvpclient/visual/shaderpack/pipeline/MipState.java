package me.hazch.pvpclient.visual.shaderpack.pipeline;

/**
 * Which textures of the colour buffers have mipmaps that no longer match their picture. A texture's mipmaps are only ever
 * looked at by a pass that reads it, so they need making only just before such a read, and only if something wrote the texture
 * since they were last made. Making them after every write instead, as soon as a pass is done, repeats the work for buffers
 * that are written several times before anyone reads them and for buffers nothing reads again.
 *
 * <p>Every texture starts out stale. Whoever draws into a texture must say so ({@link #written} / {@link #writtenAll}) before
 * anything can read it; saying so too often only costs a repeat, never a wrong picture. Render thread only.
 */
public final class MipState {

	private static final int SLOTS = 2;

	private final boolean[][] stale;

	public MipState(int buffers) {
		stale = new boolean[buffers][SLOTS];
		for (boolean[] slots : stale) {
			java.util.Arrays.fill(slots, true);
		}
	}

	/** Something drew into texture {@code slot} of {@code buffer} (or copied or cleared it). */
	public void written(int buffer, int slot) {
		stale[buffer][slot] = true;
	}

	/** Something may have drawn into texture {@code slot} of every buffer, as the game does into the world's framebuffer. */
	public void writtenAll(int slot) {
		for (boolean[] slots : stale) {
			slots[slot] = true;
		}
	}

	/**
	 * Whether the mipmaps of this texture have to be made before it is read. When true the caller makes them, and they count
	 * as current from now on.
	 */
	public boolean takeIfStale(int buffer, int slot) {
		boolean wasStale = stale[buffer][slot];
		stale[buffer][slot] = false;
		return wasStale;
	}
}
