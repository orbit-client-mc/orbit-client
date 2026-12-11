package me.hazch.pvpclient.performance.culling;

/**
 * The inputs of an entity's last occlusion test: the eye and the box tested. Rays depend on nothing else but the
 * blocks, so while these are exactly the same the answer is too, unless a block changed in between.
 */
public final class CullQuery {

	private static final int VALUES = 9;

	private final double[] values = new double[VALUES];

	public boolean matches(double eyeX, double eyeY, double eyeZ,
			double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		double[] v = values;
		return v[0] == eyeX && v[1] == eyeY && v[2] == eyeZ
			&& v[3] == minX && v[4] == minY && v[5] == minZ
			&& v[6] == maxX && v[7] == maxY && v[8] == maxZ;
	}

	public void set(double eyeX, double eyeY, double eyeZ,
			double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		double[] v = values;
		v[0] = eyeX;
		v[1] = eyeY;
		v[2] = eyeZ;
		v[3] = minX;
		v[4] = minY;
		v[5] = minZ;
		v[6] = maxX;
		v[7] = maxY;
		v[8] = maxZ;
	}
}
