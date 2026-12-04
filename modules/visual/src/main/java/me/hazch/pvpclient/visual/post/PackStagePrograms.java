package me.hazch.pvpclient.visual.post;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import me.hazch.pvpclient.visual.shaderpack.ShaderPack;
import me.hazch.pvpclient.visual.shaderpack.gbuffers.GeometryProgramChoice;
import me.hazch.pvpclient.visual.shaderpack.gbuffers.GeometryStage;
import me.hazch.pvpclient.visual.shaderpack.gbuffers.ProgramState;
import me.hazch.pvpclient.visual.shaderpack.option.OptionValues;
import me.hazch.pvpclient.visual.shaderpack.pipeline.DrawBuffers;
import me.hazch.pvpclient.visual.shaderpack.pipeline.SourceFinalizer;
import me.hazch.pvpclient.visual.shaderpack.properties.ShaderProperties;
import me.hazch.pvpclient.visual.shaderpack.source.PackText;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

/**
 * The pack's programs for what the game draws itself (the sky, entities, the hand...), each stage with the program the pack has for
 * it or the one that stands in. Built when the pack is loaded, so a program that does not compile is found then and not in the
 * middle of a frame. The terrain and the water are not here: Celeritas draws them ({@link PackTerrainPrograms}).
 */
final class PackStagePrograms {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Visual");

	/** The stages the game's drawing is hooked for; the others are drawn the usual way, into colortex0 alone. */
	static final Set<GeometryStage> HOOKED = Collections.unmodifiableSet(EnumSet.of(GeometryStage.ENTITIES, GeometryStage.BLOCK,
		GeometryStage.HAND, GeometryStage.SKY_BASIC, GeometryStage.SKY_TEXTURED, GeometryStage.CLOUDS, GeometryStage.TEXTURED,
		GeometryStage.TEXTURED_LIT, GeometryStage.WEATHER, GeometryStage.LINES, GeometryStage.DAMAGED_BLOCK,
		GeometryStage.ARMOR_GLINT, GeometryStage.SPIDER_EYES));

	private static final PackStagePrograms NONE = new PackStagePrograms(Map.of(), List.of());
	private static final int MAX_MESSAGE = 500;

	private final Map<GeometryStage, StageProgram> byStage;
	private final List<StageProgram> all;

	private PackStagePrograms(Map<GeometryStage, StageProgram> byStage, List<StageProgram> all) {
		this.byStage = byStage;
		this.all = all;
	}

	/** A pack that draws nothing itself. */
	static PackStagePrograms none() {
		return NONE;
	}

	/**
	 * Compiles the program of each hooked stage the pack has one for. Every program is also added to {@code built} as soon as it
	 * exists, so the caller can delete them if something later fails.
	 *
	 * A program that cannot be used is logged and left out: its stages are drawn the game's own way.
	 */
	static PackStagePrograms build(ShaderPack pack, OptionValues values, Map<String, String> macros, ShaderProperties properties,
			List<PackProgram> built) {
		Map<String, StageProgram> byName = new HashMap<>();
		Set<String> unusable = new HashSet<>();
		Map<GeometryStage, StageProgram> byStage = new EnumMap<>(GeometryStage.class);
		List<StageProgram> all = new ArrayList<>();
		for (GeometryStage stage : HOOKED) {
			Optional<String> name = GeometryProgramChoice.programFor(stage, pack, properties);
			if (name.isEmpty() || unusable.contains(name.get())) {
				continue;
			}
			StageProgram program = byName.get(name.get());
			if (program == null) {
				try {
					program = compile(pack, name.get(), values, macros, properties);
				} catch (RuntimeException e) {
					// What the game draws on its own (a cloud, a particle) can do without the pack's program: the pack stays on.
					unusable.add(name.get());
					LOGGER.warn("Shader pack {}: {} cannot be used, so what it would draw is drawn the game's own way: {}", pack.name(),
						name.get(), PackText.clean(String.valueOf(e.getMessage()), MAX_MESSAGE));
					continue;
				}
				built.add(program.program());
				byName.put(name.get(), program);
				all.add(program);
			}
			byStage.put(stage, program);
		}
		if (!byStage.isEmpty()) {
			LOGGER.info("Shader pack {}: draws {}", pack.name(), describe(byStage));
		}
		return byStage.isEmpty() ? NONE : new PackStagePrograms(byStage, List.copyOf(all));
	}

	private static StageProgram compile(ShaderPack pack, String name, OptionValues values, Map<String, String> macros,
			ShaderProperties properties) {
		return compile(pack, name, values, macros, properties, true);
	}

	/**
	 * @param needsColour whether the program has to write a colour buffer: the one that draws a shadow map need not, its depth is the map
	 */
	static StageProgram compile(ShaderPack pack, String name, OptionValues values, Map<String, String> macros,
			ShaderProperties properties, boolean needsColour) {
		String fragment = pack.source(name + ".fsh", values);
		DrawBuffers draw = DrawBuffers.parseGeometry(fragment, macros);
		if (needsColour && draw.targets().isEmpty()) {
			throw new IllegalStateException(name + " writes to no colour buffer this renderer supports");
		}
		if (!draw.unsupported().isEmpty()) {
			LOGGER.warn("Shader pack {}: {} also names colour buffers {} that are not supported and are ignored", pack.name(), name,
				draw.unsupported().stream().limit(PackText.MAX_PROBLEMS).toList());
		}
		if (draw.slots().size() > GL11.glGetInteger(GL20.GL_MAX_DRAW_BUFFERS)) {
			throw new IllegalStateException(name + " writes " + draw.slots().size() + " buffers at once, more than this graphics card allows");
		}
		SourceFinalizer.Finished vertex = SourceFinalizer.finish(pack.source(name + ".vsh", values), macros);
		PackProgram program = PackProgram.build(name, vertex, SourceFinalizer.finish(fragment, macros));
		List<String> problems = new ArrayList<>();
		ProgramState state = ProgramState.of(properties, name, problems);
		problems.stream().limit(PackText.MAX_PROBLEMS).forEach(problem -> LOGGER.warn("Shader pack {}: shaders.properties: {}", pack.name(), problem));
		try {
			return StageProgram.of(name, program, draw.slots().stream().mapToInt(Integer::intValue).toArray(), state);
		} catch (IllegalStateException e) {
			program.delete();
			throw e;
		}
	}

	private static String describe(Map<GeometryStage, StageProgram> byStage) {
		List<String> parts = new ArrayList<>();
		byStage.forEach((stage, program) -> parts.add(stage.name().toLowerCase(java.util.Locale.ROOT) + " with " + program.name()));
		return String.join(", ", parts);
	}

	/** The program that draws {@code stage}, or null when the pack has none for it and the game's own drawing stands. */
	StageProgram programFor(GeometryStage stage) {
		return byStage.get(stage);
	}

	/** Frees the programs (the ones in {@code built} are the caller's to free if the pack never finished loading). */
	void delete() {
		all.forEach(StageProgram::delete);
	}
}
