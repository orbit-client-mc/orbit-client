package me.hazch.pvpclient.visual.shaderpack.pipeline;

import java.util.Arrays;
import java.util.Optional;

/**
 * The formats a pack can ask for in {@code const int colortexNFormat = RGBA16;}, with the OpenGL internal format each one is
 * stored as. Only formats a colour buffer can be drawn into and sampled as a plain {@code sampler2D} are here: the integer and
 * the signed-normalised ones of OptiFine's list are left out.
 */
public enum BufferFormat {
	R8(0x8229, false),
	RG8(0x822B, false),
	RGB8(0x8051, false),
	RGBA8(0x8058, false),
	R16(0x822A, false),
	RG16(0x822C, false),
	RGB16(0x8054, false),
	RGBA16(0x805B, false),
	R16F(0x822D, true),
	RG16F(0x822F, true),
	RGB16F(0x881B, true),
	RGBA16F(0x881A, true),
	R32F(0x822E, true),
	RG32F(0x8230, true),
	RGB32F(0x8815, true),
	RGBA32F(0x8814, true),
	RGB5_A1(0x8057, false),
	RGB10_A2(0x8059, false),
	R11F_G11F_B10F(0x8C3A, true);

	private final int glInternalFormat;
	private final boolean floatingPoint;

	BufferFormat(int glInternalFormat, boolean floatingPoint) {
		this.glInternalFormat = glInternalFormat;
		this.floatingPoint = floatingPoint;
	}

	/** The {@code GL_*} internal format code, written out so this stays free of OpenGL. */
	public int glInternalFormat() {
		return glInternalFormat;
	}

	/** Whether the texels are floating point, which decides the type an empty texture is declared with. */
	public boolean isFloatingPoint() {
		return floatingPoint;
	}

	public static Optional<BufferFormat> named(String name) {
		return Arrays.stream(values()).filter(format -> format.name().equals(name)).findFirst();
	}
}
