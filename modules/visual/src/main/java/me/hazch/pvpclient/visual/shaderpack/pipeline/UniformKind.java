package me.hazch.pvpclient.visual.shaderpack.pipeline;

import java.util.Set;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfFloat;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfIVec2;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfInt;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfMat4;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfVec2;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfVec3;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue.OfVec4;

/**
 * The GLSL type of a uniform as the driver reports it, and which of our values it can be given. Setting a uniform
 * with the wrong {@code glUniform*} call is a silent GL error, so the call is chosen from this, not from the value.
 */
public enum UniformKind {
	FLOAT, INT, VEC2, VEC3, VEC4, IVEC2, MAT4,
	/** A {@code bool}: set as the integer 0 or 1. */
	BOOL,
	/** A {@code sampler2D}. */
	SAMPLER_2D,
	/** A {@code sampler2DShadow}: a depth texture read with a comparison. */
	SAMPLER_2D_SHADOW,
	/** A sampler of another kind (cube, 3D, array...): it gets a texture unit of its own and no texture. */
	SAMPLER_OTHER,
	/** Anything this renderer does not set. */
	OTHER;

	// The values of the GL_* type enums, written out so this stays free of OpenGL.
	private static final int GL_INT = 0x1404;
	private static final int GL_FLOAT = 0x1406;
	private static final int GL_BOOL = 0x8B56;
	private static final int GL_FLOAT_VEC2 = 0x8B50;
	private static final int GL_FLOAT_VEC3 = 0x8B51;
	private static final int GL_FLOAT_VEC4 = 0x8B52;
	private static final int GL_INT_VEC2 = 0x8B53;
	private static final int GL_FLOAT_MAT4 = 0x8B5C;
	private static final int GL_SAMPLER_2D = 0x8B5E;
	private static final int GL_SAMPLER_2D_SHADOW = 0x8B62;
	private static final Set<Integer> OTHER_SAMPLERS = Set.of(
		0x8B5D, 0x8B5F, 0x8B60, 0x8B61, 0x8B63, 0x8B64, 0x8DC0, 0x8DC1, 0x8DC2, 0x8DC3, 0x8DC4, 0x8DC5,
		0x8DC6, 0x8DC7, 0x8DC8, 0x8DC9, 0x8DCA, 0x8DCB, 0x8DCC, 0x8DCD, 0x8DCE, 0x8DCF, 0x8DD0, 0x8DD1, 0x8DD2,
		0x8DD3, 0x8DD4, 0x8DD5, 0x8DD6, 0x8DD7, 0x8DD8);

	/** The kind for a type code from {@code glGetActiveUniform}. */
	public static UniformKind of(int glType) {
		return switch (glType) {
			case GL_FLOAT -> FLOAT;
			case GL_INT -> INT;
			case GL_BOOL -> BOOL;
			case GL_FLOAT_VEC2 -> VEC2;
			case GL_FLOAT_VEC3 -> VEC3;
			case GL_FLOAT_VEC4 -> VEC4;
			case GL_INT_VEC2 -> IVEC2;
			case GL_FLOAT_MAT4 -> MAT4;
			case GL_SAMPLER_2D -> SAMPLER_2D;
			case GL_SAMPLER_2D_SHADOW -> SAMPLER_2D_SHADOW;
			default -> OTHER_SAMPLERS.contains(glType) ? SAMPLER_OTHER : OTHER;
		};
	}

	public boolean isSampler() {
		return this == SAMPLER_2D || this == SAMPLER_2D_SHADOW || this == SAMPLER_OTHER;
	}

	/** Whether a uniform of this kind can be set from {@code value}. An integer may be given to a float uniform. */
	public boolean accepts(UniformValue value) {
		return switch (this) {
			case FLOAT -> value instanceof OfFloat || value instanceof OfInt;
			case INT, BOOL -> value instanceof OfInt;
			case VEC2 -> value instanceof OfVec2 || value instanceof OfIVec2;
			case VEC3 -> value instanceof OfVec3;
			case VEC4 -> value instanceof OfVec4;
			case IVEC2 -> value instanceof OfIVec2;
			case MAT4 -> value instanceof OfMat4;
			default -> false;
		};
	}
}
