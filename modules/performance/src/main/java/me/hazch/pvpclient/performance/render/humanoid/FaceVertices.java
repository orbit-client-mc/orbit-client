package me.hazch.pvpclient.performance.render.humanoid;

/**
 * One box face as vanilla 1.8.9 compiles it into a model part's display list ({@code Polygon.compile}), written as eight
 * floats per vertex: position times the scale, texture u and v, and the normal GL ends up reading. The normal is worked out
 * the same way (cross product of two edges, normalised with a float square root) and packed the same way, which truncates
 * each component to an int before scaling it to a byte: only -127, 0 or 127 survive, read by GL as -1, 0 or 1.
 */
public final class FaceVertices {

	public static final int FLOATS_PER_VERTEX = 8;
	public static final int VERTICES = 4;
	private static final double DEGENERATE = 1.0E-4;
	private static final int BYTE_SCALE = 127;
	private static final float BYTE_MAX = 127.0F;

	private FaceVertices() {
	}

	/**
	 * @param positions 4 vertices x, y, z (model units, unscaled)
	 * @param uvs       4 vertices u, v
	 * @param flipNormal vanilla's per-face flag
	 * @return the index after the 32 floats written at {@code at}
	 */
	public static int write(double[] positions, float[] uvs, boolean flipNormal, float scale, float[] out, int at) {
		// vanilla: a = v1 - v0 reversed (v0 - v1), b = v2 - v1, n = normalize(b x a)
		double ax = positions[0] - positions[3];
		double ay = positions[1] - positions[4];
		double az = positions[2] - positions[5];
		double bx = positions[6] - positions[3];
		double by = positions[7] - positions[4];
		double bz = positions[8] - positions[5];
		double nx = by * az - bz * ay;
		double ny = bz * ax - bx * az;
		double nz = bx * ay - by * ax;
		double length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
		if (length < DEGENERATE) {
			nx = 0.0;
			ny = 0.0;
			nz = 0.0;
		} else {
			nx /= length;
			ny /= length;
			nz /= length;
		}
		float fx = (float) nx;
		float fy = (float) ny;
		float fz = (float) nz;
		if (flipNormal) {
			fx = -fx;
			fy = -fy;
			fz = -fz;
		}
		float normalX = packed(fx) / BYTE_MAX;
		float normalY = packed(fy) / BYTE_MAX;
		float normalZ = packed(fz) / BYTE_MAX;
		int o = at;
		for (int v = 0; v < VERTICES; v++) {
			out[o] = (float) (positions[v * 3] * scale);
			out[o + 1] = (float) (positions[v * 3 + 1] * scale);
			out[o + 2] = (float) (positions[v * 3 + 2] * scale);
			out[o + 3] = uvs[v * 2];
			out[o + 4] = uvs[v * 2 + 1];
			out[o + 5] = normalX;
			out[o + 6] = normalY;
			out[o + 7] = normalZ;
			o += FLOATS_PER_VERTEX;
		}
		return o;
	}

	/** {@code BufferBuilder.normal}'s byte for one component: {@code (byte) ((int) c * 127 & 255)}. */
	static byte packed(float component) {
		return (byte) ((int) component * BYTE_SCALE & 0xFF);
	}
}
