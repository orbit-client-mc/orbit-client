package me.hazch.pvpclient.visual.shaderpack.pipeline;

/** The few matrix operations the uniforms need. Matrices are 16 floats, column-major, as OpenGL keeps them. */
public final class MatrixMath {

	public static final int SIZE = 16;

	/** Used when a matrix is not a perspective projection. */
	public static final float DEFAULT_NEAR = 0.05F;
	public static final float DEFAULT_FAR = 256.0F;

	private static final float EPSILON = 1.0E-9F;
	private static final int M22 = 10;
	private static final int M32 = 14;

	private MatrixMath() {
	}

	public static float[] identity() {
		float[] identity = new float[SIZE];
		for (int i = 0; i < 4; i++) {
			identity[i * 5] = 1.0F;
		}
		return identity;
	}

	/** {@code a * b}: the transformation that applies {@code b} first, then {@code a}. */
	public static float[] multiply(float[] a, float[] b) {
		float[] out = new float[SIZE];
		for (int column = 0; column < 4; column++) {
			for (int row = 0; row < 4; row++) {
				double sum = 0.0;
				for (int k = 0; k < 4; k++) {
					sum += (double) a[k * 4 + row] * b[column * 4 + k];
				}
				out[column * 4 + row] = (float) sum;
			}
		}
		return out;
	}

	/** A turn of {@code degrees} about the X axis, counter-clockwise looking down the axis toward the origin, as OpenGL's rotate. */
	public static float[] rotationX(float degrees) {
		double radians = Math.toRadians(degrees);
		float cos = (float) Math.cos(radians);
		float sin = (float) Math.sin(radians);
		float[] m = identity();
		m[5] = cos;
		m[6] = sin;
		m[9] = -sin;
		m[10] = cos;
		return m;
	}

	public static float[] rotationY(float degrees) {
		double radians = Math.toRadians(degrees);
		float cos = (float) Math.cos(radians);
		float sin = (float) Math.sin(radians);
		float[] m = identity();
		m[0] = cos;
		m[2] = -sin;
		m[8] = sin;
		m[10] = cos;
		return m;
	}

	public static float[] rotationZ(float degrees) {
		double radians = Math.toRadians(degrees);
		float cos = (float) Math.cos(radians);
		float sin = (float) Math.sin(radians);
		float[] m = identity();
		m[0] = cos;
		m[1] = sin;
		m[4] = -sin;
		m[5] = cos;
		return m;
	}

	public static float[] translation(float x, float y, float z) {
		float[] m = identity();
		m[12] = x;
		m[13] = y;
		m[14] = z;
		return m;
	}

	/** OpenGL's {@code glOrtho}: the box {@code left..right, bottom..top, -near..-far} in view space becomes the clip cube. */
	public static float[] ortho(float left, float right, float bottom, float top, float near, float far) {
		float[] m = new float[SIZE];
		m[0] = 2.0F / (right - left);
		m[5] = 2.0F / (top - bottom);
		m[10] = -2.0F / (far - near);
		m[12] = -(right + left) / (right - left);
		m[13] = -(top + bottom) / (top - bottom);
		m[14] = -(far + near) / (far - near);
		m[15] = 1.0F;
		return m;
	}

	/** {@code m} applied to the point or direction {@code (x, y, z, w)}; the four numbers that come out. */
	public static float[] transform(float[] m, float x, float y, float z, float w) {
		float[] out = new float[4];
		for (int row = 0; row < 4; row++) {
			out[row] = m[row] * x + m[4 + row] * y + m[8 + row] * z + m[12 + row] * w;
		}
		return out;
	}

	/** The inverse of {@code m}; a matrix that cannot be inverted gives the identity. */
	public static float[] invert(float[] m) {
		double[] a = new double[SIZE];
		for (int i = 0; i < SIZE; i++) {
			a[i] = m[i];
		}
		double[] inverse = invert(a);
		if (inverse == null) {
			return identity();
		}
		float[] out = new float[SIZE];
		for (int i = 0; i < SIZE; i++) {
			out[i] = (float) inverse[i];
		}
		return out;
	}

	/** {@code {near, far}} of a perspective projection; the defaults for anything else. */
	public static float[] nearFar(float[] projection) {
		float m22 = projection[M22];
		float m32 = projection[M32];
		float nearDenominator = m22 - 1.0F;
		float farDenominator = m22 + 1.0F;
		if (Math.abs(nearDenominator) < EPSILON || Math.abs(farDenominator) < EPSILON || projection[11] > -0.5F) {
			return new float[] {DEFAULT_NEAR, DEFAULT_FAR};
		}
		return new float[] {m32 / nearDenominator, m32 / farDenominator};
	}

	/** Gauss-Jordan elimination with partial pivoting; null when singular. */
	private static double[] invert(double[] source) {
		double[][] work = new double[4][8];
		for (int row = 0; row < 4; row++) {
			for (int column = 0; column < 4; column++) {
				work[row][column] = source[column * 4 + row];
			}
			work[row][4 + row] = 1.0;
		}
		for (int pivot = 0; pivot < 4; pivot++) {
			int best = pivot;
			for (int row = pivot + 1; row < 4; row++) {
				if (Math.abs(work[row][pivot]) > Math.abs(work[best][pivot])) {
					best = row;
				}
			}
			if (Math.abs(work[best][pivot]) < EPSILON) {
				return null;
			}
			double[] swap = work[pivot];
			work[pivot] = work[best];
			work[best] = swap;
			eliminate(work, pivot);
		}
		double[] result = new double[SIZE];
		for (int row = 0; row < 4; row++) {
			for (int column = 0; column < 4; column++) {
				result[column * 4 + row] = work[row][4 + column];
			}
		}
		return result;
	}

	private static void eliminate(double[][] work, int pivot) {
		double divisor = work[pivot][pivot];
		for (int column = 0; column < 8; column++) {
			work[pivot][column] /= divisor;
		}
		for (int row = 0; row < 4; row++) {
			if (row == pivot) {
				continue;
			}
			double factor = work[row][pivot];
			for (int column = 0; column < 8; column++) {
				work[row][column] -= factor * work[pivot][column];
			}
		}
	}
}
