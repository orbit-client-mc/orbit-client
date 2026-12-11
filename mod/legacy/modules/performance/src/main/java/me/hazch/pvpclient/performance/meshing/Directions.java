package me.hazch.pvpclient.performance.meshing;

import net.minecraft.util.math.Direction;

/**
 * {@code Direction.values()} clones its array on every call, and the block renderer calls it several times per
 * block and per light lookup while meshing chunks. Every caller only iterates or reads the length, so one
 * shared copy serves them all. Never write to it.
 */
public final class Directions {

	public static final Direction[] ALL = Direction.values();

	private Directions() {
	}
}
