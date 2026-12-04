package me.hazch.pvpclient.visual.post;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import me.hazch.pvpclient.visual.shaderpack.ShaderPack;
import me.hazch.pvpclient.visual.shaderpack.blocks.BlockProperties;
import me.hazch.pvpclient.visual.shaderpack.gbuffers.GeometryProgramChoice;
import me.hazch.pvpclient.visual.shaderpack.gbuffers.TerrainProgramChoice;
import me.hazch.pvpclient.visual.shaderpack.option.OptionStore;
import me.hazch.pvpclient.visual.shaderpack.option.OptionValues;
import me.hazch.pvpclient.visual.shaderpack.pipeline.BufferSettings;
import me.hazch.pvpclient.visual.shaderpack.pipeline.CustomUniforms;
import me.hazch.pvpclient.visual.shaderpack.pipeline.DrawBuffers;
import me.hazch.pvpclient.visual.shaderpack.pipeline.FrameState;
import me.hazch.pvpclient.visual.shaderpack.pipeline.PackConstants;
import me.hazch.pvpclient.visual.shaderpack.pipeline.ProgramSources;
import me.hazch.pvpclient.visual.shaderpack.pipeline.PassScale;
import me.hazch.pvpclient.visual.shaderpack.pipeline.PingPong;
import me.hazch.pvpclient.visual.shaderpack.pipeline.SamplerNames;
import me.hazch.pvpclient.visual.shaderpack.pipeline.SourceFinalizer;
import me.hazch.pvpclient.visual.shaderpack.pipeline.Stage;
import me.hazch.pvpclient.visual.shaderpack.pipeline.Stage.Phase;
import me.hazch.pvpclient.visual.shaderpack.pipeline.StageChain;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformKind;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue;
import me.hazch.pvpclient.visual.shaderpack.pipeline.Uniforms;
import me.hazch.pvpclient.visual.shaderpack.preprocess.StandardMacros;
import me.hazch.pvpclient.visual.shaderpack.properties.ShaderProperties;
import me.hazch.pvpclient.visual.shaderpack.source.PackDiscovery;
import me.hazch.pvpclient.visual.shaderpack.source.PackSource;
import me.hazch.pvpclient.visual.shaderpack.source.PackText;
import me.hazch.pvpclient.visual.terrain.BlockIdTable;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * A shader pack that has been read and compiled, ready to draw: its composite and final programs and the colour
 * buffers they work in. Everything here runs on the render thread with the GL state saved by the caller.
 */
final class PackRuntime {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Visual");
	/** Texture units the caller saves and restores; the minimum a GL 3 driver has for fragment shaders. */
	static final int MAX_UNITS = 16;
	private static final String CENTER_DEPTH_UNIFORM = "centerDepthSmooth";

	/**
	 * A full-screen program. {@code slots} is where each {@code gl_FragData} entry goes (a buffer number, or
	 * {@link DrawBuffers#SKIPPED}); {@code targets} is the buffers it writes, each once, which are the ones that swap.
	 */
	private record Pass(String name, PackProgram program, int[] slots, List<Integer> targets, PassScale scale) {
	}

	private final ShaderPack pack;
	private final OptionValues values;
	private final Map<String, String> macros;
	private final ShaderProperties properties;
	private final List<Pass> prepares;
	private final List<Pass> deferreds;
	private final List<Pass> composites;
	private final Pass finalPass;
	private final boolean[] written;
	private final boolean[] read;
	private final boolean gbuffers;
	private final PackDummies dummies;
	private final BufferSettings bufferSettings;
	private final PackConstants constants;
	private final CustomUniforms customUniforms;
	private final PackStagePrograms stagePrograms;
	/** The pack's shadow map; null when it has none or nothing reads it. */
	private final PackShadow shadow;
	/** Whether any pass of the pack reads {@code centerDepthSmooth}: the depth at the centre is only measured for those that do. */
	private final boolean readsCenterDepth;
	private final CenterDepth centerDepth = new CenterDepth();
	private PackBuffers buffers;
	private PackTerrainPrograms terrain;
	/** The world was drawn into the pack's own framebuffer this frame, and {@link #render} has not shown it yet. */
	private boolean worldBound;
	/** The passes that run in the middle of the world are running: a depth texture then is the world's own, which they may read. */
	private boolean inWorldPass;

	private PackRuntime(ShaderPack pack, OptionValues values, Map<String, String> macros, ShaderProperties properties,
			List<Pass> prepares, List<Pass> deferreds, List<Pass> composites, Pass finalPass, boolean[] written, boolean[] read, boolean gbuffers, PackDummies dummies,
			BufferSettings bufferSettings, PackConstants constants, CustomUniforms customUniforms, PackStagePrograms stagePrograms,
				PackShadow shadow) {
		this.pack = pack;
		this.values = values;
		this.macros = Map.copyOf(macros);
		this.properties = properties;
		this.prepares = prepares;
		this.deferreds = deferreds;
		this.composites = composites;
		this.finalPass = finalPass;
		this.written = written;
		this.read = read;
		this.gbuffers = gbuffers;
		this.dummies = dummies;
		this.bufferSettings = bufferSettings;
		this.constants = constants;
		this.customUniforms = customUniforms;
		this.stagePrograms = stagePrograms;
		this.shadow = shadow;
		this.readsCenterDepth = gbuffers && Stream.of(prepares, deferreds, composites, finalPass == null ? List.<Pass>of() : List.of(finalPass))
			.flatMap(List::stream)
			.anyMatch(pass -> pass.program().uniforms().stream().anyMatch(uniform -> uniform.name().equals(CENTER_DEPTH_UNIFORM)));
	}

	/**
	 * Reads and compiles the pack called {@code name} in {@code shaderpacks}.
	 *
	 * @throws IllegalStateException when it cannot be used; the message says why and is fit for the log
	 */
	static PackRuntime load(Path shaderpacks, String name) throws IOException {
		PackDiscovery.Entry entry = PackDiscovery.find(shaderpacks, name)
			.orElseThrow(() -> new IllegalStateException("No shader pack called '" + name + "' in " + shaderpacks));
		PackSource source = PackDiscovery.open(entry);
		ShaderPack pack;
		try {
			pack = ShaderPack.load(source);
		} catch (RuntimeException e) {
			// Not a pack after all: the zip must not stay open (and locked on Windows) until the game exits.
			source.close();
			throw e;
		}
		List<PackProgram> built = new ArrayList<>();
		try {
			return build(pack, OptionStore.load(shaderpacks, entry.name(), pack.options()), built);
		} catch (IOException | RuntimeException e) {
			built.forEach(PackProgram::delete);
			pack.close();
			throw e;
		}
	}

	/** Compiles the pack's passes into {@code built} (so the caller can delete them if this fails) and reads its settings. */
	private static PackRuntime build(ShaderPack pack, OptionValues values, List<PackProgram> built) throws IOException {
		Map<String, String> glMacros = GlDiagnostics.macros();
		Map<String, String> macros = new HashMap<>(StandardMacros.minecraft(System.getProperty("os.name", "")));
		macros.putAll(glMacros);
		ShaderProperties properties = pack.properties(values, glMacros);
		StageChain chain = StageChain.plan(pack, properties);
		logProblems(pack, pack.problems());
		logProblems(pack, chain.problems());
		boolean gbuffers = TerrainProgramChoice.providesTerrain(pack, properties);
		warnAboutPassesNotRun(pack, chain, gbuffers);
		boolean[] written = new boolean[DrawBuffers.MAX_TARGETS];
		boolean[] read = new boolean[DrawBuffers.MAX_TARGETS];
		// What runs before the geometry and between the opaque geometry and the translucent needs the world drawn into the pack's
		// own buffers.
		List<Pass> prepares = new ArrayList<>();
		List<Pass> deferreds = new ArrayList<>();
		if (gbuffers) {
			for (Stage stage : chain.of(Phase.PREPARE, Phase.DEFERRED)) {
				Pass pass = compile(pack, stage, values, macros, properties, written, read);
				built.add(pass.program());
				(stage.phase() == Phase.PREPARE ? prepares : deferreds).add(pass);
			}
		}
		List<Pass> composites = new ArrayList<>();
		Pass finalPass = null;
		for (Stage stage : chain.of(Phase.COMPOSITE, Phase.FINAL)) {
			Pass pass = compile(pack, stage, values, macros, properties, written, read);
			built.add(pass.program());
			if (stage.phase() == Phase.FINAL) {
				finalPass = pass;
			} else {
				composites.add(pass);
			}
		}
		if (composites.isEmpty() && finalPass == null) {
			throw new IllegalStateException(pack.name() + " has no composite or final program to run");
		}
		PackStagePrograms stagePrograms = PackStagePrograms.none();
		if (gbuffers) {
			markGbufferTargets(pack, values, macros, written);
			stagePrograms = PackStagePrograms.build(pack, values, macros, properties, built);
		}
		ProgramSources programSources = ProgramSources.read(pack, values, macros);
		logProblems(pack, programSources.problems());
		BufferSettings bufferSettings = bufferSettings(pack, programSources);
		PackConstants constants = PackConstants.parse(programSources.sources());
		CustomUniforms customUniforms = CustomUniforms.parse(properties.entriesStartingWith("uniform.", "variable."),
			Uniforms.scalarNames());
		logProblems(pack, customUniforms.problems());
		PackShadow shadow = gbuffers
			? PackShadow.create(pack, values, macros, programSources.sources(), constants, properties, built) : null;
		PackDummies dummies = PackDummies.create(constants.noiseTextureResolution());
		try {
			PackRuntime runtime = new PackRuntime(pack, values, macros, properties, prepares, deferreds, composites, finalPass, written, read,
				gbuffers, dummies, bufferSettings, constants, customUniforms, stagePrograms, shadow);
			if (gbuffers) {
				publishBlockIds(pack, values, glMacros);
			} else {
				BlockIdTable.clear();
			}
			return runtime;
		} catch (RuntimeException e) {
			dummies.delete();
			BlockIdTable.clear();
			throw e;
		}
	}

	private static void logProblems(ShaderPack pack, List<String> problems) {
		problems.stream().limit(PackText.MAX_PROBLEMS + 1L).forEach(problem -> LOGGER.warn("Shader pack {}: {}", pack.name(), problem));
	}

	/** The ids the pack's programs see for each block, from its {@code block.properties}; the chunk meshers read them from here. */
	private static void publishBlockIds(ShaderPack pack, OptionValues values, Map<String, String> glMacros) {
		BlockProperties blockProperties = pack.blockProperties(values, glMacros);
		blockProperties.problems().forEach(problem -> LOGGER.warn("Shader pack {}: {}", pack.name(), problem));
		BlockIdTable.publish(pack.name(), blockProperties);
	}

	/**
	 * Every colour buffer a geometry program writes needs a texture to be drawn into, even if no composite reads it. Only the
	 * programs some stage draws with count, each with the outputs it is drawn with ({@link DrawBuffers#parseGeometry}).
	 */
	private static void markGbufferTargets(ShaderPack pack, OptionValues values, Map<String, String> macros, boolean[] written) {
		for (String program : GeometryProgramChoice.reachablePrograms(name -> GeometryProgramChoice.hasBothShaders(pack, name))) {
			for (int target : DrawBuffers.parseGeometry(pack.source(program + ".fsh", values), macros).targets()) {
				written[target] = true;
			}
		}
	}

	/** The passes that need the world drawn into the pack's own buffers, for a pack that does not, say so rather than vanish. */
	private static void warnAboutPassesNotRun(ShaderPack pack, StageChain chain, boolean gbuffers) {
		List<String> notRun = gbuffers ? List.of() : chain.of(Phase.PREPARE, Phase.DEFERRED).stream().map(Stage::program).toList();
		if (!notRun.isEmpty()) {
			LOGGER.warn("Shader pack {}: {} are not run yet, so the pack will not look right", pack.name(), notRun);
		}
	}

	private static Pass compile(ShaderPack pack, Stage stage, OptionValues values, Map<String, String> macros,
			ShaderProperties properties, boolean[] written, boolean[] read) {
		String fragment = pack.source(stage.program() + ".fsh", values);
		DrawBuffers draw = DrawBuffers.parse(fragment, macros);
		boolean isFinal = stage.phase() == Phase.FINAL;
		if (!isFinal && draw.targets().isEmpty()) {
			throw new IllegalStateException(stage.program() + " writes to no colour buffer this renderer supports");
		}
		if (!draw.unsupported().isEmpty()) {
			LOGGER.warn("Shader pack {}: {} also names colour buffers {} that are not supported and are ignored",
				pack.name(), stage.program(), draw.unsupported().stream().limit(PackText.MAX_PROBLEMS).toList());
		}
		if (!isFinal && draw.slots().size() > GL11.glGetInteger(GL20.GL_MAX_DRAW_BUFFERS)) {
			throw new IllegalStateException(stage.program() + " writes " + draw.slots().size()
				+ " buffers at once, more than this graphics card allows");
		}
		SourceFinalizer.Finished vertexSource = SourceFinalizer.finish(pack.source(stage.program() + ".vsh", values), macros);
		PackProgram program = PackProgram.build(stage.program(), vertexSource, SourceFinalizer.finish(fragment, macros));
		if (program.samplerCount() > MAX_UNITS) {
			program.delete();
			throw new IllegalStateException(stage.program() + " reads " + program.samplerCount() + " textures, more than the " + MAX_UNITS
				+ " this renderer provides");
		}
		List<Integer> targets = isFinal ? List.of() : draw.targets();
		int[] slots = isFinal ? new int[0] : draw.slots().stream().mapToInt(Integer::intValue).toArray();
		for (int target : targets) {
			written[target] = true;
		}
		markRead(program, read);
		return new Pass(stage.program(), program, slots, targets, passScale(pack, stage, properties));
	}

	/** {@code scale.<program>} from {@code shaders.properties}; the whole screen when the pack has none or it makes no sense. */
	private static PassScale passScale(ShaderPack pack, Stage stage, ShaderProperties properties) {
		Optional<String> text = properties.get("scale." + stage.program());
		if (text.isEmpty()) {
			return PassScale.FULL;
		}
		Optional<PassScale> scale = PassScale.parse(text.get());
		if (scale.isEmpty()) {
			LOGGER.warn("Shader pack {}: scale.{} is not a size this renderer understands; the whole screen is used", pack.name(),
				stage.program());
		}
		return scale.orElse(PassScale.FULL);
	}

	/** What the pack says about its colour buffers, in the programs it has: formats, clearing, mipmaps. */
	private static BufferSettings bufferSettings(ShaderPack pack, ProgramSources sources) {
		BufferSettings settings = BufferSettings.parse(sources.sources());
		settings.problems().forEach(problem -> LOGGER.warn("Shader pack {}: {}", pack.name(), problem));
		return settings;
	}

	private static void markRead(PackProgram program, boolean[] read) {
		for (PackProgram.Uniform uniform : program.uniforms()) {
			SamplerNames.colorBuffer(uniform.name()).ifPresent(buffer -> {
				if (uniform.kind().isSampler() && buffer < read.length) {
					read[buffer] = true;
				}
			});
		}
	}

	String name() {
		return pack.name();
	}

	int passCount() {
		return prepares.size() + deferreds.size() + composites.size() + (finalPass == null ? 0 : 1);
	}

	/**
	 * Draws the pack over the picture in {@code framebuffer} (a colour attachment of {@code width} by {@code height}
	 * pixels), which ends up holding the result.
	 */
	void render(int framebuffer, int width, int height, FrameState frame) {
		ensureBuffers(width, height);
		Map<String, UniformValue> uniforms = Uniforms.compute(frame);
		// A world drawn into the pack's own buffers is already where the passes start; otherwise the picture is copied in.
		boolean drawnInBuffers = worldBound;
		worldBound = false;
		if (!drawnInBuffers) {
			buffers.copyScene(framebuffer);
			buffers.clearUnused();
		} else if (readsCenterDepth) {
			centerDepth.measure(buffers.gbufferFramebuffer(), buffers.width, buffers.height);
		}
		PingPong state = PingPong.INITIAL;
		for (Pass pass : composites) {
			GpuTimers.mark(pass.name());
			pass.program().use();
			// The mipmaps a pass reads are made here, if the buffer was drawn into since they were last made.
			bindSamplers(pass.program(), state);
			setUniforms(pass.program(), uniforms);
			buffers.bindForWriting(pass.slots(), state);
			PackQuad.draw(pass.scale().viewport(buffers.width, buffers.height));
			state = state.afterPass(pass.targets());
		}
		GpuTimers.mark("history copies");
		buffers.keepHistory(state);
		if (finalPass == null) {
			buffers.showColor0(framebuffer, state);
			return;
		}
		GpuTimers.mark(finalPass.name());
		finalPass.program().use();
		bindSamplers(finalPass.program(), state);
		setUniforms(finalPass.program(), uniforms);
		GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
		PackQuad.draw(width, height);
	}

	private void ensureBuffers(int width, int height) {
		if (buffers != null && buffers.hasSize(width, height)) {
			return;
		}
		if (buffers != null) {
			buffers.delete();
		}
		buffers = PackBuffers.create(width, height, written, read, gbuffers, bufferSettings);
		if (gbuffers) {
			LOGGER.info("Shader pack {}: world framebuffer ready ({}x{}, colortex {}, depth)", pack.name(), width, height,
				IntStream.range(0, written.length).filter(buffers::has).boxed().toList());
		}
	}

	/**
	 * The depth at the centre of the screen as of a frame or two ago, for the pack's {@code centerDepthSmooth}; the middle of the
	 * range until the first measurement, and always when no pass reads it.
	 */
	float centerDepth() {
		return centerDepth.last();
	}

	/** Whether the world is drawn into the pack's own framebuffer, which lets the terrain use the pack's programs. */
	boolean usesGbuffers() {
		return gbuffers;
	}

	/** The pack's programs for what the game draws itself (the sky, entities, the hand...), built when the pack was loaded. */
	PackStagePrograms stagePrograms() {
		return stagePrograms;
	}

	/** The pack's programs for the terrain, built the first time each is needed. */
	PackTerrainPrograms terrainPrograms() {
		if (terrain == null) {
			terrain = new PackTerrainPrograms(this);
		}
		return terrain;
	}

	ShaderPack pack() {
		return pack;
	}

	/** The pack's {@code shaders.properties}, read with the options it was loaded with. */
	ShaderProperties properties() {
		return properties;
	}

	OptionValues values() {
		return values;
	}

	Map<String, String> macros() {
		return macros;
	}

	PackDummies dummies() {
		return dummies;
	}

	PackConstants constants() {
		return constants;
	}

	CustomUniforms customUniforms() {
		return customUniforms;
	}

	/**
	 * Binds the framebuffer the world is drawn into this frame, cleared for it, and returns its id. The game's own
	 * clear right after takes care of colortex0 and the depth. Call with the GL state saved by the caller.
	 */
	int beginWorld(int width, int height) {
		ensureBuffers(width, height);
		buffers.beginGbuffers();
		worldBound = true;
		return buffers.gbufferFramebuffer();
	}

	/** Whether the world of this frame is being drawn into the pack's framebuffer. */
	boolean worldBound() {
		return worldBound;
	}

	/** Points {@code gl_FragData} of the program about to draw at the pack's buffers; see {@link PackBuffers#useDrawBuffers}. */
	void useDrawBuffers(int[] slots) {
		buffers.useDrawBuffers(slots);
	}

	void resetDrawBuffers() {
		buffers.resetDrawBuffers();
	}

	/** The pack gave up after the world was drawn into its buffers: what was drawn still has to reach {@code framebuffer}. */
	void showWorldWithoutPack(int framebuffer) {
		if (worldBound && buffers != null && buffers.hasGbuffers()) {
			buffers.blitWorldTo(framebuffer);
		}
		worldBound = false;
	}

	/** Whether the pack has passes to run between the opaque geometry and the translucent. */
	boolean hasDeferred() {
		return !deferreds.isEmpty();
	}

	/** Whether the pack has passes to run before the geometry is drawn. */
	boolean hasPrepare() {
		return !prepares.isEmpty();
	}

	/**
	 * The world of this frame is cleared and the camera is set; nothing is drawn yet. Runs the pack's {@code prepare} passes over
	 * the cleared buffers. Call with the GL state saved by the caller; see {@link #runInWorld}.
	 *
	 * @param uniforms asked for only when there are passes to run
	 */
	void beginGeometry(Supplier<Map<String, UniformValue>> uniforms) {
		if (worldBound && buffers != null && buffers.hasGbuffers()) {
			runInWorld(prepares, uniforms);
		}
	}

	/**
	 * The opaque geometry of the world is drawn and the translucent (water, glass) is next. Keeps the depth drawn so far, which is
	 * what {@code depthtex1} reads from here on, and runs the pack's {@code deferred} passes over the buffers the geometry
	 * filled. Call with the GL state saved by the caller: it binds framebuffers, textures and programs.
	 *
	 * @param uniforms asked for only when there are passes to run
	 */
	void beginTranslucents(Supplier<Map<String, UniformValue>> uniforms) {
		if (!worldBound || buffers == null || !buffers.hasGbuffers()) {
			return;
		}
		buffers.copyOpaqueDepth();
		runInWorld(deferreds, uniforms);
	}

	/**
	 * Runs full-screen passes over the buffers of the world while it is being drawn: they read and write like the passes after the
	 * world, and then what they made is put back where the geometry that follows draws. Binds framebuffers, textures and programs,
	 * so the caller saves the GL state.
	 */
	private void runInWorld(List<Pass> passes, Supplier<Map<String, UniformValue>> uniforms) {
		if (passes.isEmpty()) {
			return;
		}
		Map<String, UniformValue> values = uniforms.get();
		inWorldPass = true;
		try {
			PingPong state = PingPong.INITIAL;
			for (Pass pass : passes) {
				GpuTimers.mark(pass.name());
				pass.program().use();
				// The mipmaps a pass reads are made here, if the buffer was drawn into since they were last made.
				bindSamplers(pass.program(), state);
				setUniforms(pass.program(), values);
				buffers.bindForWriting(pass.slots(), state);
				PackQuad.draw(pass.scale().viewport(buffers.width, buffers.height));
				state = state.afterPass(pass.targets());
			}
			// The geometry still to come draws into the first texture of each buffer, and so do the passes after the world start there.
			buffers.returnToWorld(state);
		} finally {
			inWorldPass = false;
		}
	}

	/** The opaque world's depth of this frame once it has been kept, else 0; it is never the texture the world is drawn into. */
	int opaqueDepthTexture() {
		return buffers == null ? 0 : buffers.opaqueDepthTexture();
	}

	/** The pack's shadow map, or null when it has none. */
	PackShadow shadow() {
		return shadow;
	}

	/** The shadow map's texture for this sampler, or 0 when it is not one of its textures or there is nothing to read yet. */
	int shadowTextureFor(PackProgram.Uniform uniform) {
		return shadow == null ? 0 : shadow.textureFor(uniform, dummies);
	}

	/**
	 * What a sampler of a geometry program reads that no texture of the game is: the shadow map when it is one and has been drawn,
	 * otherwise the stand-in of its kind.
	 */
	int standInFor(PackProgram.Uniform uniform) {
		int shadowTexture = shadowTextureFor(uniform);
		return shadowTexture != 0 ? shadowTexture : PackSamplers.standIn(uniform, dummies, opaqueDepthTexture());
	}

	/** Points {@code gl_FragData} of the shadow program about to draw at the shadow map's colour buffers. */
	void useShadowDrawBuffers(int[] slots) {
		shadow.useDrawBuffers(slots);
	}

	/** Each sampler of the program gets a unit of its own, with the texture it names or one of the right kind. */
	private void bindSamplers(PackProgram program, PingPong state) {
		int unit = 0;
		for (PackProgram.Uniform uniform : program.uniforms()) {
			if (!uniform.kind().isSampler()) {
				continue;
			}
			GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
			GL11.glBindTexture(GL11.GL_TEXTURE_2D, textureFor(uniform, state));
			GL20.glUniform1i(uniform.location(), unit);
			unit++;
		}
		GL13.glActiveTexture(GL13.GL_TEXTURE0);
	}

	private int textureFor(PackProgram.Uniform uniform, PingPong state) {
		if (uniform.kind() == UniformKind.SAMPLER_OTHER) {
			return 0;
		}
		int shadowTexture = shadowTextureFor(uniform);
		if (shadowTexture != 0) {
			return shadowTexture;
		}
		// A comparison sampler needs a texture with the comparison switched on, whatever it is called.
		if (uniform.kind() == UniformKind.SAMPLER_2D_SHADOW) {
			return dummies.litShadow;
		}
		if (SamplerNames.isNoise(uniform.name())) {
			return dummies.noise;
		}
		var color = SamplerNames.colorBuffer(uniform.name());
		if (color.isPresent() && buffers.has(color.getAsInt())) {
			return buffers.mainForReading(color.getAsInt(), state);
		}
		var depth = SamplerNames.depthTexture(uniform.name());
		if (depth.isPresent()) {
			return depthTextureFor(depth.getAsInt());
		}
		// With no shadow map to read, a depth of 1.0 (nothing in the way) reads as lit; black would read as in shadow.
		return SamplerNames.isShadowDepth(uniform.name()) ? dummies.farDepth : dummies.color;
	}

	/**
	 * What {@code depthtex<index>} reads. Between the geometry passes (nothing translucent is drawn yet) it is the world's own depth;
	 * after the world, {@code depthtex1} and {@code depthtex2} are the opaque depth kept before the water and {@code depthtex0}
	 * is the depth of everything, copied before the game clears it for the hand.
	 */
	private int depthTextureFor(int index) {
		if (inWorldPass) {
			return buffers.worldDepthTexture();
		}
		int opaque = buffers.opaqueDepthTexture();
		if (opaque != 0 && PackSamplers.readsOpaqueDepth(index)) {
			return opaque;
		}
		return SceneDepth.ready() ? SceneDepth.worldTexture() : dummies.farDepth;
	}

	private static void setUniforms(PackProgram program, Map<String, UniformValue> values) {
		PackProgram.apply(program.uniforms(), values);
	}

	void release() {
		BlockIdTable.clear();
		if (terrain != null) {
			terrain.delete();
			terrain = null;
		}
		stagePrograms.delete();
		if (shadow != null) {
			shadow.release();
		}
		prepares.forEach(pass -> pass.program().delete());
		deferreds.forEach(pass -> pass.program().delete());
		composites.forEach(pass -> pass.program().delete());
		if (finalPass != null) {
			finalPass.program().delete();
		}
		if (buffers != null) {
			buffers.delete();
		}
		centerDepth.delete();
		dummies.delete();
		pack.close();
	}
}
