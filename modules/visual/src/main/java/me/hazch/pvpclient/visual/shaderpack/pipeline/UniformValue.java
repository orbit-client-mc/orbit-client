package me.hazch.pvpclient.visual.shaderpack.pipeline;

import java.util.Arrays;

/** The value of one {@code uniform} of a pack's program, with the GLSL type it has to be given as. */
public sealed interface UniformValue {

	record OfInt(int value) implements UniformValue {
	}

	record OfFloat(float value) implements UniformValue {
	}

	record OfIVec2(int x, int y) implements UniformValue {
	}

	record OfVec2(float x, float y) implements UniformValue {
	}

	record OfVec3(float x, float y, float z) implements UniformValue {
	}

	record OfVec4(float x, float y, float z, float w) implements UniformValue {
	}

	/** A 4x4 matrix, 16 numbers in column-major order (the layout OpenGL takes). */
	record OfMat4(float[] values) implements UniformValue {

		public OfMat4 {
			if (values.length != MatrixMath.SIZE) {
				throw new IllegalArgumentException("A 4x4 matrix has 16 values, not " + values.length);
			}
			values = values.clone();
		}

		@Override
		public float[] values() {
			return values.clone();
		}

		@Override
		public boolean equals(Object other) {
			return other instanceof OfMat4 matrix && Arrays.equals(values, matrix.values);
		}

		@Override
		public int hashCode() {
			return Arrays.hashCode(values);
		}

		@Override
		public String toString() {
			return "OfMat4" + Arrays.toString(values);
		}
	}
}
