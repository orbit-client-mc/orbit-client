package me.hazch.pvpclient.visual.post;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import me.hazch.pvpclient.visual.shaderpack.gbuffers.ProgramState;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformKind;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

/**
 * A pack program that draws something the game draws itself (entities, the sky...), with the units its textures are on. The
 * texture of what is drawn and the lightmap stay where the game bound them (units 0 and 1); every other sampler is given a
 * unit from {@link #EXTRA_UNIT_BASE} up and a stand-in texture, bound each time the program is switched on because the terrain
 * leaves those units unbound.
 */
final class StageProgram {

	/** Units 0 and 1 are the game's and 2 is used by its own texture combiners; the stand-ins start above them. */
	static final int EXTRA_UNIT_BASE = PackSamplers.FIRST_EXTRA_UNIT;
	static final int MAX_EXTRA_UNITS = 13;
	private static final String ENTITY_COLOR = "entityColor";

	private record Extra(PackProgram.Uniform uniform, int unit) {
	}

	private final String name;
	private final PackProgram program;
	private final int[] slots;
	private final List<PackProgram.Uniform> gameTextures;
	private final List<PackProgram.Uniform> lightmaps;
	private final List<Extra> extras;
	private final ProgramState state;
	/** Where the program reads {@code entityColor}, the tint of a hurt mob; -1 when it does not. */
	private final int entityColorLocation;
	/** The world pass whose values the program was last given, so the work is done once per pass however often it is switched on. */
	private int uniformsPass = -1;

	private StageProgram(String name, PackProgram program, int[] slots, List<PackProgram.Uniform> gameTextures,
			List<PackProgram.Uniform> lightmaps, List<Extra> extras, ProgramState state, int entityColorLocation) {
		this.name = name;
		this.program = program;
		this.slots = slots;
		this.gameTextures = gameTextures;
		this.lightmaps = lightmaps;
		this.extras = extras;
		this.state = state;
		this.entityColorLocation = entityColorLocation;
	}

	/**
	 * @param slots where each {@code gl_FragData} entry goes ({@link PackRuntime#useDrawBuffers})
	 * @param state the blending and alpha test the pack asks of the program
	 * @throws IllegalStateException when the program reads more textures than there are units for
	 */
	static StageProgram of(String name, PackProgram program, int[] slots, ProgramState state) {
		List<PackProgram.Uniform> gameTextures = new ArrayList<>();
		List<PackProgram.Uniform> lightmaps = new ArrayList<>();
		List<Extra> extras = new ArrayList<>();
		int entityColorLocation = -1;
		for (PackProgram.Uniform uniform : program.uniforms()) {
			if (uniform.name().equals(ENTITY_COLOR) && uniform.kind() == UniformKind.VEC4) {
				entityColorLocation = uniform.location();
			}
			if (!uniform.kind().isSampler()) {
				continue;
			}
			if (PackSamplers.isTexture(uniform.name())) {
				gameTextures.add(uniform);
			} else if (PackSamplers.isLightmap(uniform.name())) {
				lightmaps.add(uniform);
			} else {
				extras.add(new Extra(uniform, EXTRA_UNIT_BASE + extras.size()));
			}
		}
		if (extras.size() > MAX_EXTRA_UNITS) {
			throw new IllegalStateException(name + " reads " + extras.size() + " textures besides the one of what is drawn and the lightmap, "
				+ "more than the " + MAX_EXTRA_UNITS + " this renderer has units for");
		}
		return new StageProgram(name, program, slots.clone(), List.copyOf(gameTextures), List.copyOf(lightmaps), List.copyOf(extras),
			state, entityColorLocation);
	}

	String name() {
		return name;
	}

	PackProgram program() {
		return program;
	}

	/** What the pack asks of the blending and the alpha test while this program draws. */
	ProgramState state() {
		return state;
	}

	/**
	 * Switches the program on for what the game draws next. The framebuffer must be the pack's. {@code frameUniforms} is asked for
	 * only when the program has not been given this world pass's values yet.
	 */
	void activate(PackRuntime runtime, int worldPass, Supplier<Map<String, UniformValue>> frameUniforms) {
		activate(runtime, worldPass, frameUniforms, runtime::useDrawBuffers);
	}

	/**
	 * As {@link #activate(PackRuntime, int, Supplier)} for a framebuffer that is not the world's (the shadow map's): {@code drawBuffers}
	 * points {@code gl_FragData} at that framebuffer's buffers, given where each entry goes.
	 */
	void activate(PackRuntime runtime, int worldPass, Supplier<Map<String, UniformValue>> frameUniforms, Consumer<int[]> drawBuffers) {
		program.use();
		for (PackProgram.Uniform uniform : gameTextures) {
			GL20.glUniform1i(uniform.location(), PackSamplers.TEXTURE_UNIT);
		}
		for (PackProgram.Uniform uniform : lightmaps) {
			GL20.glUniform1i(uniform.location(), PackSamplers.LIGHTMAP_UNIT);
		}
		bindExtras(runtime);
		if (uniformsPass != worldPass) {
			PackProgram.apply(program.uniforms(), frameUniforms.get());
			uniformsPass = worldPass;
		}
		drawBuffers.accept(slots);
	}

	/**
	 * Gives the program the tint the game is drawing a mob with ({@code entityColor}: red when it is hurt), or none. The program
	 * must be the one in use, which is checked: nothing happens otherwise.
	 */
	void setEntityColor(float[] color) {
		if (entityColorLocation >= 0 && program.isInUse()) {
			GL20.glUniform4f(entityColorLocation, color[0], color[1], color[2], color[3]);
		}
	}

	private void bindExtras(PackRuntime runtime) {
		if (extras.isEmpty()) {
			return;
		}
		// The game caches which unit is active: it must be the same one afterwards, whatever goes wrong in between.
		int activeUnit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
		try {
			for (Extra extra : extras) {
				GL13.glActiveTexture(GL13.GL_TEXTURE0 + extra.unit());
				GL11.glBindTexture(GL11.GL_TEXTURE_2D, runtime.standInFor(extra.uniform()));
				GL20.glUniform1i(extra.uniform().location(), extra.unit());
			}
		} finally {
			GL13.glActiveTexture(activeUnit);
		}
	}

	void delete() {
		program.delete();
	}
}
