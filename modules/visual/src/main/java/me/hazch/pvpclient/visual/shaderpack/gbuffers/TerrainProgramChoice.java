package me.hazch.pvpclient.visual.shaderpack.gbuffers;

import java.util.Optional;
import me.hazch.pvpclient.visual.shaderpack.ShaderPack;
import me.hazch.pvpclient.visual.shaderpack.properties.ShaderProperties;

/**
 * Which of a pack's geometry programs draws the terrain. A pack may leave out the more specific program and the next one
 * stands in, as in OptiFine: {@code gbuffers_terrain}, then {@code gbuffers_textured_lit}, {@code gbuffers_textured} and
 * {@code gbuffers_basic}; translucent terrain (water) starts with {@code gbuffers_water}. A program needs both its vertex
 * and its fragment shader to count, and one the pack switched off with {@code program.<name>.enabled} does not.
 */
public final class TerrainProgramChoice {

	/** Every geometry program of a pack starts with this. */
	public static final String PREFIX = GeometryStage.PREFIX;

	private TerrainProgramChoice() {
	}

	/** Whether the pack has a program that can draw the terrain, so its world is worth drawing into its own buffers. */
	public static boolean providesTerrain(ShaderPack pack, ShaderProperties properties) {
		return programFor(pack, properties, false).isPresent();
	}

	/** The name of the pack's program for opaque ({@code translucent} false) or translucent terrain, if it has one. */
	public static Optional<String> programFor(ShaderPack pack, ShaderProperties properties, boolean translucent) {
		return GeometryProgramChoice.programFor(translucent ? GeometryStage.WATER : GeometryStage.TERRAIN, pack, properties);
	}
}
