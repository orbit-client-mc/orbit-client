package me.hazch.pvpclient.cosmetics.cape;

import java.util.List;

/**
 * The game's cape box with a whole picture on it. The corners and their order are the game's, so it is lit the same;
 * only where each takes its colour differs: the full picture outside and inside, and on the four thin edges the strip
 * of the picture that runs along each.
 */
public final class CapeGeometry {

	/** A corner: where it is, in model pixels, and the point of the picture it takes, from 0 to 1. */
	public record Corner(float x, float y, float z, float u, float v) {
	}

	private static final float LEFT = -5;
	private static final float RIGHT = 5;
	private static final float TOP = 0;
	private static final float BOTTOM = 16;
	/** The side seen from behind: the game turns the box around when drawing it. */
	private static final float OUTSIDE = -1;
	private static final float INSIDE = 0;
	/** One model pixel, the depth of the box, as a part of the picture's width and height. */
	private static final float STRIP_U = 1 / (RIGHT - LEFT);
	private static final float STRIP_V = 1 / (BOTTOM - TOP);

	private static final List<List<Corner>> FACES = List.of(
		List.of(side(RIGHT, TOP, INSIDE), side(RIGHT, TOP, OUTSIDE), side(RIGHT, BOTTOM, OUTSIDE),
			side(RIGHT, BOTTOM, INSIDE)),
		List.of(side(LEFT, TOP, OUTSIDE), side(LEFT, TOP, INSIDE), side(LEFT, BOTTOM, INSIDE),
			side(LEFT, BOTTOM, OUTSIDE)),
		List.of(end(RIGHT, TOP, INSIDE), end(LEFT, TOP, INSIDE), end(LEFT, TOP, OUTSIDE), end(RIGHT, TOP, OUTSIDE)),
		List.of(end(RIGHT, BOTTOM, OUTSIDE), end(LEFT, BOTTOM, OUTSIDE), end(LEFT, BOTTOM, INSIDE),
			end(RIGHT, BOTTOM, INSIDE)),
		List.of(outer(RIGHT, TOP), outer(LEFT, TOP), outer(LEFT, BOTTOM), outer(RIGHT, BOTTOM)),
		List.of(inner(LEFT, TOP), inner(RIGHT, TOP), inner(RIGHT, BOTTOM), inner(LEFT, BOTTOM)));

	private CapeGeometry() {
	}

	public static List<List<Corner>> faces() {
		return FACES;
	}

	private static Corner outer(float x, float y) {
		return new Corner(x, y, OUTSIDE, across(x), down(y));
	}

	/** Mirrored, so that it reads the right way from the side it is seen from. */
	private static Corner inner(float x, float y) {
		return new Corner(x, y, INSIDE, 1 - across(x), down(y));
	}

	/** A corner of the left or right edge. */
	private static Corner side(float x, float y, float z) {
		float inward = z == INSIDE ? (x == LEFT ? STRIP_U : -STRIP_U) : 0;
		return new Corner(x, y, z, across(x) + inward, down(y));
	}

	/** A corner of the top or bottom edge. */
	private static Corner end(float x, float y, float z) {
		float inward = z == INSIDE ? (y == TOP ? STRIP_V : -STRIP_V) : 0;
		return new Corner(x, y, z, across(x), down(y) + inward);
	}

	private static float across(float x) {
		return (x - LEFT) / (RIGHT - LEFT);
	}

	private static float down(float y) {
		return (y - TOP) / (BOTTOM - TOP);
	}
}
