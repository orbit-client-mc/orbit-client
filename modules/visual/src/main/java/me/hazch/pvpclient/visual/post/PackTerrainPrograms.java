package me.hazch.pvpclient.visual.post;

import java.util.HashMap;
import java.util.Map;
import me.hazch.pvpclient.visual.shaderpack.ShaderPack;
import me.hazch.pvpclient.visual.shaderpack.gbuffers.TerrainProgramChoice;
import me.hazch.pvpclient.visual.shaderpack.gbuffers.TerrainTranslator;
import me.hazch.pvpclient.visual.shaderpack.pipeline.DrawBuffers;
import me.hazch.pvpclient.visual.shaderpack.pipeline.SourceFinalizer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.embeddedt.embeddium.impl.gl.attribute.GlVertexAttribute;
import org.embeddedt.embeddium.impl.gl.shader.GlProgram;
import org.embeddedt.embeddium.impl.gl.shader.GlShader;
import org.embeddedt.embeddium.impl.gl.shader.ShaderConstants;
import org.embeddedt.embeddium.impl.gl.shader.ShaderParser;
import org.embeddedt.embeddium.impl.gl.shader.ShaderType;
import org.embeddedt.embeddium.impl.render.chunk.shader.ChunkShaderInterface;
import org.embeddedt.embeddium.impl.render.chunk.shader.ChunkShaderOptions;
import org.embeddedt.embeddium.impl.render.chunk.terrain.TerrainRenderPass;
import org.embeddedt.embeddium.impl.render.chunk.vertex.format.ChunkVertexLayout;
import org.embeddedt.embeddium.impl.render.chunk.vertex.format.ChunkVertexType;
import org.embeddedt.embeddium.impl.render.chunk.vertex.format.VertexFetchGenerator;
import org.embeddedt.embeddium.impl.render.chunk.vertex.format.VertexFetchMode;
import org.embeddedt.embeddium.impl.render.shader.ShaderLoader;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

/**
 * The pack's geometry programs for the terrain, built over Celeritas's own chunk vertex handling: the pack's text is
 * translated ({@link TerrainTranslator}), the vertex-format library of Celeritas is imported into it, and the result is
 * compiled by Celeritas's shader loader like its own terrain shader. One program per Celeritas pass (solid, cutout,
 * translucent), kept for the session.
 */
final class PackTerrainPrograms {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Visual");
	private static final String TRANSLUCENT_PASS = "translucent";

	private final PackRuntime runtime;
	private static final String SHADOW_PROGRAM = "shadow";

	private final Map<ChunkShaderOptions, GlProgram<ChunkShaderInterface>> built = new HashMap<>();
	private final Map<ChunkShaderOptions, GlProgram<ChunkShaderInterface>> builtShadow = new HashMap<>();

	PackTerrainPrograms(PackRuntime runtime) {
		this.runtime = runtime;
	}

	/**
	 * @throws IllegalStateException when the pack's program cannot be built; the message says why
	 */
	GlProgram<ChunkShaderInterface> programFor(ChunkShaderOptions options) {
		GlProgram<ChunkShaderInterface> program = built.get(options);
		if (program == null) {
			program = build(options, false);
			built.put(options, program);
		}
		return program;
	}

	/**
	 * The pack's {@code shadow} program for a terrain pass, which draws the shadow map instead of the world.
	 *
	 * @throws IllegalStateException when the pack's program cannot be built; the message says why
	 */
	GlProgram<ChunkShaderInterface> shadowProgramFor(ChunkShaderOptions options) {
		GlProgram<ChunkShaderInterface> program = builtShadow.get(options);
		if (program == null) {
			program = build(options, true);
			builtShadow.put(options, program);
		}
		return program;
	}

	private GlProgram<ChunkShaderInterface> build(ChunkShaderOptions options, boolean shadow) {
		TerrainRenderPass pass = options.pass();
		boolean translucent = TRANSLUCENT_PASS.equals(pass.name());
		ShaderPack pack = runtime.pack();
		String name = shadow ? SHADOW_PROGRAM : TerrainProgramChoice.programFor(pack, runtime.properties(), translucent).orElseThrow(
			() -> new IllegalStateException(pack.name() + " has no program for the " + pass.name() + " terrain"));
		String fragmentText = pack.source(name + ".fsh", runtime.values());
		// The same rule as the stages' programs and the buffers that are allocated: an undeclared program gets the outputs it writes.
		DrawBuffers draw = DrawBuffers.parseGeometry(fragmentText, runtime.macros());
		// A shadow program may write no colour at all: the depth is the map.
		if (!shadow && draw.targets().isEmpty()) {
			throw new IllegalStateException(name + " writes to no colour buffer this renderer supports");
		}
		if (draw.slots().size() > GL11.glGetInteger(GL20.GL_MAX_DRAW_BUFFERS)) {
			throw new IllegalStateException(name + " writes " + draw.slots().size() + " buffers at once, more than this graphics card allows");
		}
		String vertexSource = SourceFinalizer.finish(TerrainTranslator.vertex(pack.source(name + ".vsh", runtime.values())),
			runtime.macros()).source();
		String fragmentSource = SourceFinalizer.finish(TerrainTranslator.fragment(fragmentText), runtime.macros()).source();

		if (pass.vertexFetchMode() != VertexFetchMode.ATTRIBUTES) {
			throw new IllegalStateException("Celeritas fetches the terrain's vertices from a buffer texture ("
				+ pass.vertexFetchMode() + "); the pack's program needs plain vertex attributes. Remove -Dceleritas.preferVertexPulling");
		}
		ChunkVertexType vertexType = pass.vertexType();
		Map<String, String> libraries = VertexFetchGenerator.sources(vertexType, pass.primitiveType().getVerticesPerPrimitive(),
			pass.vertexFetchMode(), ShaderLoader.useLegacyGlsl());
		ShaderConstants constants = options.constants();
		var provider = ShaderLoader.sourceProvider(libraries);

		GlShader vertex = null;
		GlShader fragment = null;
		try {
			vertex = new GlShader(ShaderType.VERTEX, name + ".vsh",
				ShaderLoader.downgradeIfNeeded(ShaderType.VERTEX, ShaderParser.parseShader(vertexSource, provider, constants)));
			fragment = new GlShader(ShaderType.FRAGMENT, name + ".fsh",
				ShaderLoader.downgradeIfNeeded(ShaderType.FRAGMENT, ShaderParser.parseShader(fragmentSource, provider, constants)));
			GlProgram.Builder builder = GlProgram.builder("pvpclient:" + name).attachShader(vertex).attachShader(fragment);
			int location = 0;
			for (GlVertexAttribute attribute : ChunkVertexLayout.requireAttributes(vertexType.getLayout()).getAttributes()) {
				builder.bindAttribute(attribute.getName(), location++);
			}
			PackTerrainInterface shaderInterface = new PackTerrainInterface(runtime, pass, draw.slots().stream().mapToInt(Integer::intValue).toArray(),
				shadow);
			GlProgram<ChunkShaderInterface> program = builder.link(context -> shaderInterface);
			shaderInterface.attach(program.handle());
			LOGGER.info("Shader pack {}: {} {} drawn with {} (colour buffers {})", pack.name(), pass.name(), shadow ? "shadow map" : "terrain", name,
				draw.slots());
			return program;
		} catch (RuntimeException e) {
			throw new IllegalStateException("Could not build " + name + " for the " + pass.name() + (shadow ? " shadow map: " : " terrain: ")
				+ e.getMessage(), e);
		} finally {
			if (vertex != null) {
				vertex.delete();
			}
			if (fragment != null) {
				fragment.delete();
			}
		}
	}

	void delete() {
		built.values().forEach(GlProgram::delete);
		built.clear();
		builtShadow.values().forEach(GlProgram::delete);
		builtShadow.clear();
	}
}
