package me.hazch.pvpclient.performance.culling;

/**
 * Is any part of a box visible from a point, given which blocks are opaque full cubes? Casts rays from the eye
 * to the box centre and its eight corners (pulled slightly inside) through the voxel grid, and the box is
 * visible as soon as one ray reaches its target without crossing an opaque block. Errs on the side of visible:
 * boxes close to the eye, far away, or seen from inside a block are never culled.
 */
public final class OcclusionCuller {

	@FunctionalInterface
	public interface Opacity {
		boolean isOpaque(int x, int y, int z);
	}

	/** Boxes whose expanded bounds contain the eye are always drawn (riding, hugging, clipping). */
	private static final double NEAR_MARGIN = 1.5;
	/** Past this, rays get long and entities small; leave them to the vanilla distance limits. */
	private static final double MAX_DISTANCE = 128.0;
	/** Sample points sit this far inside the box so they are not on a block boundary. */
	private static final double INSET = 0.05;

	private OcclusionCuller() {
	}

	public static boolean isVisible(Opacity world, double eyeX, double eyeY, double eyeZ,
			double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		if (eyeX > minX - NEAR_MARGIN && eyeX < maxX + NEAR_MARGIN
			&& eyeY > minY - NEAR_MARGIN && eyeY < maxY + NEAR_MARGIN
			&& eyeZ > minZ - NEAR_MARGIN && eyeZ < maxZ + NEAR_MARGIN) {
			return true;
		}
		double centerX = (minX + maxX) / 2;
		double centerY = (minY + maxY) / 2;
		double centerZ = (minZ + maxZ) / 2;
		double dx = centerX - eyeX;
		double dy = centerY - eyeY;
		double dz = centerZ - eyeZ;
		if (dx * dx + dy * dy + dz * dz > MAX_DISTANCE * MAX_DISTANCE) {
			return true;
		}
		if (world.isOpaque(floor(eyeX), floor(eyeY), floor(eyeZ))) {
			return true;
		}
		if (reaches(world, eyeX, eyeY, eyeZ, centerX, centerY, centerZ)) {
			return true;
		}
		double x0 = minX + Math.min(INSET, (maxX - minX) / 4);
		double x1 = maxX - Math.min(INSET, (maxX - minX) / 4);
		double y0 = minY + Math.min(INSET, (maxY - minY) / 4);
		double y1 = maxY - Math.min(INSET, (maxY - minY) / 4);
		double z0 = minZ + Math.min(INSET, (maxZ - minZ) / 4);
		double z1 = maxZ - Math.min(INSET, (maxZ - minZ) / 4);
		// Top corners first: heads show over cover more often than feet.
		return reaches(world, eyeX, eyeY, eyeZ, x0, y1, z0)
			|| reaches(world, eyeX, eyeY, eyeZ, x1, y1, z0)
			|| reaches(world, eyeX, eyeY, eyeZ, x0, y1, z1)
			|| reaches(world, eyeX, eyeY, eyeZ, x1, y1, z1)
			|| reaches(world, eyeX, eyeY, eyeZ, x0, y0, z0)
			|| reaches(world, eyeX, eyeY, eyeZ, x1, y0, z0)
			|| reaches(world, eyeX, eyeY, eyeZ, x0, y0, z1)
			|| reaches(world, eyeX, eyeY, eyeZ, x1, y0, z1);
	}

	/**
	 * Walks the voxels a segment crosses (Amanatides and Woo) and fails on the first opaque one. The eye's own
	 * voxel is skipped; the target's voxel counts, since a point inside an opaque block cannot be seen.
	 */
	static boolean reaches(Opacity world, double fromX, double fromY, double fromZ, double toX, double toY, double toZ) {
		int x = floor(fromX);
		int y = floor(fromY);
		int z = floor(fromZ);
		int steps = Math.abs(floor(toX) - x) + Math.abs(floor(toY) - y) + Math.abs(floor(toZ) - z);

		double dx = toX - fromX;
		double dy = toY - fromY;
		double dz = toZ - fromZ;
		int stepX = Double.compare(dx, 0.0);
		int stepY = Double.compare(dy, 0.0);
		int stepZ = Double.compare(dz, 0.0);
		double deltaX = stepX == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / dx);
		double deltaY = stepY == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / dy);
		double deltaZ = stepZ == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / dz);
		double maxX = firstBoundary(stepX, fromX, x, deltaX);
		double maxY = firstBoundary(stepY, fromY, y, deltaY);
		double maxZ = firstBoundary(stepZ, fromZ, z, deltaZ);

		for (int i = 0; i < steps; i++) {
			if (maxX < maxY && maxX < maxZ) {
				x += stepX;
				maxX += deltaX;
			} else if (maxY < maxZ) {
				y += stepY;
				maxY += deltaY;
			} else {
				z += stepZ;
				maxZ += deltaZ;
			}
			if (world.isOpaque(x, y, z)) {
				return false;
			}
		}
		return true;
	}

	/** Ray parameter (0 at the start, 1 at the end) where the first voxel boundary on this axis is crossed. */
	private static double firstBoundary(int step, double from, int voxel, double delta) {
		if (step > 0) {
			return (voxel + 1 - from) * delta;
		}
		if (step < 0) {
			return (from - voxel) * delta;
		}
		return Double.POSITIVE_INFINITY;
	}

	private static int floor(double value) {
		int truncated = (int) value;
		return value < truncated ? truncated - 1 : truncated;
	}
}
