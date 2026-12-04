package me.hazch.pvpclient.visual.shaderpack.pipeline;

/**
 * One full-screen program of the pack that runs after the world is drawn.
 *
 * @param phase   when it runs
 * @param index   0 for {@code composite}, 1 for {@code composite1} and so on
 * @param program the program's name, such as {@code composite3}
 */
public record Stage(Phase phase, int index, String program) {

	/** In running order. */
	public enum Phase {
		/** Before the world is drawn. */
		PREPARE,
		/** Between the opaque and the translucent parts of the world. */
		DEFERRED,
		/** After the world. */
		COMPOSITE,
		/** Last: its result goes to the screen. */
		FINAL
	}
}
