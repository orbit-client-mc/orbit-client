package me.hazch.pvpclient.core.render;

/**
 * How much bigger than vanilla a name tag or hologram line is drawn at a given distance. The renderer that draws
 * the labels (performance module) and the module that decides the size (visual module) do not depend on each
 * other; this is the one point they share. Without a scaler installed every label keeps its vanilla size.
 */
public final class LabelScaling {

	/** Decides the size multiplier of a label from its distance to the camera, in blocks. */
	@FunctionalInterface
	public interface Scaler {
		/** @return 1 for vanilla size, above 1 to draw the label bigger */
		float factor(double distance);
	}

	private static volatile Scaler scaler = distance -> 1.0F;

	private LabelScaling() {
	}

	public static void install(Scaler installed) {
		scaler = installed;
	}

	public static float factor(double distance) {
		return scaler.factor(distance);
	}
}
