package me.hazch.pvpclient.visual.shaderpack.gbuffers;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import me.hazch.pvpclient.visual.shaderpack.ShaderPack;
import me.hazch.pvpclient.visual.shaderpack.properties.ShaderProperties;

/** Which of a pack's programs draws a given {@link GeometryStage}, with OptiFine's stand-ins for the ones it leaves out. */
public final class GeometryProgramChoice {

	private GeometryProgramChoice() {
	}

	/** The first program of the stage's chain that {@code usable} accepts. */
	public static Optional<String> programFor(GeometryStage stage, Predicate<String> usable) {
		return stage.programChain().stream().filter(usable).findFirst();
	}

	/** The same, for a program that counts if the pack ships both of its shaders and has not switched it off. */
	public static Optional<String> programFor(GeometryStage stage, ShaderPack pack, ShaderProperties properties) {
		return programFor(stage, isUsable(pack, properties));
	}

	/** Every program some stage would use: the ones whose outputs need buffers to be drawn into. */
	public static Set<String> reachablePrograms(Predicate<String> usable) {
		Set<String> programs = new LinkedHashSet<>();
		for (GeometryStage stage : GeometryStage.values()) {
			programFor(stage, usable).ifPresent(programs::add);
		}
		return programs;
	}

	/** Both shaders present, and not turned off with {@code program.<name>.enabled}. */
	public static Predicate<String> isUsable(ShaderPack pack, ShaderProperties properties) {
		return name -> hasBothShaders(pack, name) && properties.programEnabled(name);
	}

	/** Both shaders present: all that is asked of a program when the properties are not at hand. */
	public static boolean hasBothShaders(ShaderPack pack, String name) {
		var files = pack.filesOf(name);
		return files.contains(name + ".vsh") && files.contains(name + ".fsh");
	}
}
