package me.hazch.pvpclient.visual.shaderpack.geometry;

/**
 * What a shader pack's terrain program needs to know about a quad beyond its corners: the normal, the tangent with its
 * handedness, and the centre of its texture coordinates. Vanilla's chunk mesh carries none of these, so they are worked
 * out from the four corners when the mesh is built (OptiFine does the same).
 *
 * <p>Corners are given in order around the quad, counter-clockwise as seen from the front. The bitangent a pack gets is
 * {@code cross(tangent, normal) * handedness}, which is how OptiFine's {@code at_tangent.w} is defined.
 */
public record QuadFrame(float nx, float ny, float nz, float tx, float ty, float tz, float handedness, float midU, float midV) {

	private static final float TINY = 1e-12f;

	/** @param x, y, z, u, v the four corners; each array holds four values */
	public static QuadFrame of(float[] x, float[] y, float[] z, float[] u, float[] v) {
		float[] px = clean(x);
		float[] py = clean(y);
		float[] pz = clean(z);
		float[] pu = clean(u);
		float[] pv = clean(v);

		float[] normal = normalOf(px, py, pz);
		float midU = (pu[0] + pu[1] + pu[2] + pu[3]) * 0.25f;
		float midV = (pv[0] + pv[1] + pv[2] + pv[3]) * 0.25f;

		// Two edges that leave corner 0 and how the texture coordinates change along them.
		float e1x = px[1] - px[0];
		float e1y = py[1] - py[0];
		float e1z = pz[1] - pz[0];
		float e2x = px[3] - px[0];
		float e2y = py[3] - py[0];
		float e2z = pz[3] - pz[0];
		float du1 = pu[1] - pu[0];
		float dv1 = pv[1] - pv[0];
		float du2 = pu[3] - pu[0];
		float dv2 = pv[3] - pv[0];
		float det = du1 * dv2 - du2 * dv1;

		float[] tangent;
		float handedness = 1f;
		if (Math.abs(det) > TINY) {
			float inv = 1f / det;
			tangent = new float[] {
				(e1x * dv2 - e2x * dv1) * inv, (e1y * dv2 - e2y * dv1) * inv, (e1z * dv2 - e2z * dv1) * inv};
			float bx = (e2x * du1 - e1x * du2) * inv;
			float by = (e2y * du1 - e1y * du2) * inv;
			float bz = (e2z * du1 - e1z * du2) * inv;
			tangent = perpendicularTo(normal, tangent);
			// cross(tangent, normal)
			float cx = tangent[1] * normal[2] - tangent[2] * normal[1];
			float cy = tangent[2] * normal[0] - tangent[0] * normal[2];
			float cz = tangent[0] * normal[1] - tangent[1] * normal[0];
			handedness = cx * bx + cy * by + cz * bz < 0f ? -1f : 1f;
		} else {
			tangent = perpendicularTo(normal, new float[] {0f, 0f, 0f});
		}
		return new QuadFrame(normal[0], normal[1], normal[2], tangent[0], tangent[1], tangent[2], handedness, midU, midV);
	}

	/**
	 * Four signed, normalized bytes in one int, the first value in the lowest byte, so that writing the int little-endian
	 * and reading it as {@code GL_BYTE} ×4 normalized gives the values back. NaN becomes 0.
	 */
	public static int packSigned(float a, float b, float c, float d) {
		return (toByte(a) & 0xFF) | (toByte(b) & 0xFF) << 8 | (toByte(c) & 0xFF) << 16 | (toByte(d) & 0xFF) << 24;
	}

	/** The normal and tangent packed for the vertex attributes {@code a_Normal} and {@code a_Tangent}. */
	public int packedNormal() {
		return packSigned(nx, ny, nz, 0f);
	}

	public int packedTangent() {
		return packSigned(tx, ty, tz, handedness);
	}

	private static byte toByte(float value) {
		if (Float.isNaN(value)) {
			return 0;
		}
		float clamped = Math.max(-1f, Math.min(1f, value));
		return (byte) Math.round(clamped * 127f);
	}

	private static float[] normalOf(float[] x, float[] y, float[] z) {
		// The cross product of the diagonals is the normal of any planar quad and does not depend on which corner is first.
		float d1x = x[2] - x[0];
		float d1y = y[2] - y[0];
		float d1z = z[2] - z[0];
		float d2x = x[3] - x[1];
		float d2y = y[3] - y[1];
		float d2z = z[3] - z[1];
		float nx = d1y * d2z - d1z * d2y;
		float ny = d1z * d2x - d1x * d2z;
		float nz = d1x * d2y - d1y * d2x;
		float length = (float) Math.sqrt((double) nx * nx + (double) ny * ny + (double) nz * nz);
		if (!(length > TINY) || !Float.isFinite(length)) {
			return new float[] {0f, 1f, 0f};
		}
		return new float[] {nx / length, ny / length, nz / length};
	}

	/** {@code wanted} with its part along {@code normal} removed and scaled to length 1; any perpendicular if it has no length left. */
	private static float[] perpendicularTo(float[] normal, float[] wanted) {
		float along = wanted[0] * normal[0] + wanted[1] * normal[1] + wanted[2] * normal[2];
		float x = wanted[0] - normal[0] * along;
		float y = wanted[1] - normal[1] * along;
		float z = wanted[2] - normal[2] * along;
		float length = (float) Math.sqrt((double) x * x + (double) y * y + (double) z * z);
		if (length > 1e-6f && Float.isFinite(length)) {
			return new float[] {x / length, y / length, z / length};
		}
		// Start from the axis the normal is least aligned with.
		float ax = Math.abs(normal[0]);
		float ay = Math.abs(normal[1]);
		float az = Math.abs(normal[2]);
		float[] axis = ax <= ay && ax <= az ? new float[] {1f, 0f, 0f} : ay <= az ? new float[] {0f, 1f, 0f} : new float[] {0f, 0f, 1f};
		float dot = axis[0] * normal[0] + axis[1] * normal[1] + axis[2] * normal[2];
		float fx = axis[0] - normal[0] * dot;
		float fy = axis[1] - normal[1] * dot;
		float fz = axis[2] - normal[2] * dot;
		float fl = (float) Math.sqrt((double) fx * fx + (double) fy * fy + (double) fz * fz);
		return new float[] {fx / fl, fy / fl, fz / fl};
	}

	private static float[] clean(float[] values) {
		float[] out = new float[4];
		for (int i = 0; i < 4; i++) {
			out[i] = Float.isFinite(values[i]) ? values[i] : 0f;
		}
		return out;
	}
}
