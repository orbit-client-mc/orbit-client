package me.hazch.pvpclient.performance.render.humanoid;

/**
 * GL's model-view operations done in Java: translate, scale, rotate, push and pop on a column-major 4x4 float matrix,
 * multiplied on the right as {@code glTranslatef} and friends do. Lets a model's parts be placed on the CPU while GL's own
 * matrix stays where the model started. Not thread safe; one per render thread.
 */
public final class SoftwareMatrix {

	private static final int SIZE = 16;
	private static final int MAX_DEPTH = 32;

	private final float[] m = new float[SIZE];
	private final float[] stack = new float[SIZE * MAX_DEPTH];
	/** Whether a scale was applied since the last reset, at this depth or below. */
	private boolean scaled;
	private final boolean[] scaledStack = new boolean[MAX_DEPTH];
	private int depth;

	public SoftwareMatrix() {
		reset();
	}

	/** Back to identity with an empty stack. */
	public void reset() {
		java.util.Arrays.fill(m, 0.0F);
		m[0] = m[5] = m[10] = m[15] = 1.0F;
		depth = 0;
		scaled = false;
	}

	public void push() {
		if (depth == MAX_DEPTH) {
			throw new IllegalStateException("software matrix stack overflow");
		}
		System.arraycopy(m, 0, stack, depth * SIZE, SIZE);
		scaledStack[depth] = scaled;
		depth++;
	}

	public void pop() {
		if (depth == 0) {
			throw new IllegalStateException("software matrix stack underflow");
		}
		depth--;
		System.arraycopy(stack, depth * SIZE, m, 0, SIZE);
		scaled = scaledStack[depth];
	}

	public int depth() {
		return depth;
	}

	/** {@code glTranslatef}: M = M * T. */
	public void translate(float x, float y, float z) {
		float[] a = m;
		a[12] = a[0] * x + a[4] * y + a[8] * z + a[12];
		a[13] = a[1] * x + a[5] * y + a[9] * z + a[13];
		a[14] = a[2] * x + a[6] * y + a[10] * z + a[14];
		a[15] = a[3] * x + a[7] * y + a[11] * z + a[15];
	}

	/** {@code glScalef}: M = M * S. */
	public void scale(float x, float y, float z) {
		float[] a = m;
		for (int i = 0; i < 4; i++) {
			a[i] *= x;
			a[4 + i] *= y;
			a[8 + i] *= z;
		}
		if (x != 1.0F || y != 1.0F || z != 1.0F) {
			scaled = true;
		}
	}

	/** {@code glRotatef}: M = M * R(angle in degrees about the axis, normalised as GL does). */
	public void rotate(float degrees, float x, float y, float z) {
		double length = Math.sqrt((double) x * x + (double) y * y + (double) z * z);
		if (length == 0.0) {
			return;
		}
		double ux = x / length;
		double uy = y / length;
		double uz = z / length;
		double radians = Math.toRadians(degrees);
		double c = Math.cos(radians);
		double s = Math.sin(radians);
		double t = 1.0 - c;
		float r00 = (float) (ux * ux * t + c);
		float r10 = (float) (uy * ux * t + uz * s);
		float r20 = (float) (ux * uz * t - uy * s);
		float r01 = (float) (ux * uy * t - uz * s);
		float r11 = (float) (uy * uy * t + c);
		float r21 = (float) (uy * uz * t + ux * s);
		float r02 = (float) (ux * uz * t + uy * s);
		float r12 = (float) (uy * uz * t - ux * s);
		float r22 = (float) (uz * uz * t + c);
		float[] a = m;
		for (int i = 0; i < 4; i++) {
			float c0 = a[i];
			float c1 = a[4 + i];
			float c2 = a[8 + i];
			a[i] = c0 * r00 + c1 * r10 + c2 * r20;
			a[4 + i] = c0 * r01 + c1 * r11 + c2 * r21;
			a[8 + i] = c0 * r02 + c1 * r12 + c2 * r22;
		}
	}

	/**
	 * Appends {@code count} vertices of {@code source} (x, y, z, u, v, nx, ny, nz each, from {@code from}) to {@code out} at
	 * {@code at}, positions through the whole matrix and normals through its rotation, rescaled to their own length when a scale
	 * is in effect (GL then treats them as vanilla's untransformed normals). Returns the index after the last float written.
	 */
	public int transform(float[] source, int from, int count, float[] out, int at) {
		float[] a = m;
		float m0 = a[0], m1 = a[1], m2 = a[2];
		float m4 = a[4], m5 = a[5], m6 = a[6];
		float m8 = a[8], m9 = a[9], m10 = a[10];
		float m12 = a[12], m13 = a[13], m14 = a[14];
		boolean rescale = scaled;
		int i = from;
		int o = at;
		for (int v = 0; v < count; v++, i += 8, o += 8) {
			float x = source[i];
			float y = source[i + 1];
			float z = source[i + 2];
			out[o] = m0 * x + m4 * y + m8 * z + m12;
			out[o + 1] = m1 * x + m5 * y + m9 * z + m13;
			out[o + 2] = m2 * x + m6 * y + m10 * z + m14;
			out[o + 3] = source[i + 3];
			out[o + 4] = source[i + 4];
			float nx = source[i + 5];
			float ny = source[i + 6];
			float nz = source[i + 7];
			float tx = m0 * nx + m4 * ny + m8 * nz;
			float ty = m1 * nx + m5 * ny + m9 * nz;
			float tz = m2 * nx + m6 * ny + m10 * nz;
			if (rescale) {
				float before = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
				float after = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
				if (after > 0.0F) {
					float k = before / after;
					tx *= k;
					ty *= k;
					tz *= k;
				}
			}
			out[o + 5] = tx;
			out[o + 6] = ty;
			out[o + 7] = tz;
		}
		return o;
	}

	/** A copy of the current matrix, column-major; for tests. */
	float[] copy() {
		return m.clone();
	}
}
