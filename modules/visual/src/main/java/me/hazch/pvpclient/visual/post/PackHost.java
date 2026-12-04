package me.hazch.pvpclient.visual.post;

import java.io.IOException;
import java.util.Map;
import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.visual.VisualOptions;
import me.hazch.pvpclient.visual.shaderpack.gbuffers.GeometryStage;
import me.hazch.pvpclient.visual.shaderpack.gbuffers.StageStack;
import me.hazch.pvpclient.visual.shaderpack.pipeline.Environment;
import me.hazch.pvpclient.visual.shaderpack.pipeline.FrameClock;
import me.hazch.pvpclient.visual.shaderpack.pipeline.FrameState;
import me.hazch.pvpclient.visual.shaderpack.pipeline.MatrixMath;
import me.hazch.pvpclient.visual.shaderpack.pipeline.PackConstants;
import me.hazch.pvpclient.visual.shaderpack.pipeline.ShadowView;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue;
import me.hazch.pvpclient.visual.shaderpack.pipeline.Uniforms;
import me.hazch.pvpclient.visual.terrain.PackTerrain;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.Culler;
import net.minecraft.client.render.pipeline.RenderTarget;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.world.WorldRenderer;
import net.minecraft.entity.Entity;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.embeddedt.embeddium.impl.gl.shader.GlProgram;
import org.embeddedt.embeddium.impl.render.chunk.shader.ChunkShaderInterface;
import org.embeddedt.embeddium.impl.render.chunk.shader.ChunkShaderOptions;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * Keeps the one shader pack in use: reads it the first time a frame needs it, gives it the time and the
 * camera of each frame, and turns it off for good, with a line in the log, the first time anything goes wrong.
 *
 * <p>The pack is the one {@link PackChoice} says, a folder or {@code .zip} in the game's {@code shaderpacks} folder, and it can be
 * changed while the game runs ({@link #select}). With none chosen nothing here runs.
 *
 * <p>A pack with geometry programs ({@code gbuffers_terrain}...) has the world drawn into its own framebuffer: it is
 * bound when the world starts ({@link #beginWorld}), and given back to the main one, with the pack's full-screen passes
 * run over it, right before the HUD ({@link #endWorld}, then {@link #run}). A pack that fails in between still has the
 * world shown: the failure is noted at once and acted on when the world is over.
 */
final class PackHost {

	private static final int MAX_ERRORS_DRAINED = 16;
	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Visual");

	private static PackRuntime runtime;
	private static boolean failed;
	private static FrameClock clock = FrameClock.START;
	private static long lastFrameNanos = -1;
	private static float[] previousProjection;
	private static float[] previousModelView;
	/** The framebuffer the world is being drawn into while the pack has it; 0 when it has not. */
	private static int worldFramebuffer;
	private static int worldWidth;
	private static int worldHeight;
	private static long worldTime;
	/** What the game says about the world around the camera this frame, and what is remembered from frame to frame about it. */
	private static final PackEnvironment ENVIRONMENT = new PackEnvironment();
	private static Environment environment = Environment.NEUTRAL;
	private static PackConstants constants = PackConstants.defaults();
	/** The values of the uniforms the pack defines itself, worked out once per frame when the world starts. */
	private static Map<String, UniformValue> customUniforms = Map.of();
	private static boolean warnedAboutFrameData;
	/** What the game is, kept for the shadow pass; and whether this frame's map has been drawn (it is, once a frame). */
	private static Minecraft minecraft;
	private static boolean shadowDone;

	private static final int MATRIX_SIZE = 16;
	/** The name of the GPU timers' stage for the world itself: the terrain and whatever no stage of the pack claims. */
	static final String WORLD_LABEL = "world (terrain, rest)";
	/** What the GPU does after the pack and the built-in effects: the HUD and the swap, plus any time the CPU waits for the GPU. */
	static final String GUI_LABEL = "gui + swap + CPU wait";
	/** The names of the pack's code inside the game's drawing in the GPU timers' log. */
	private static final String STAGE_HOOK = "stage switches";
	private static final String TEXTURE_HOOK = "texture toggles";
	private static final String SHADOW_HOOK = "shadow map";
	/** What the game is drawing with the pack's programs right now, and the program of each. */
	private static final StageStack<StageProgram> STAGES = new StageStack<>();
	/** The blending and alpha test the pack asks of the program that is drawing, over what the game set. */
	private static final StageStateOverride STATE_OVERRIDE = new StageStateOverride();
	/** No tint: what {@code entityColor} is unless a mob is being drawn hurt. Never modified. */
	private static final float[] NO_ENTITY_COLOR = new float[4];
	/** The tint of the mob being drawn, given to every stage program that is switched on while it lasts. */
	private static float[] entityColor = NO_ENTITY_COLOR;
	/** The camera of the world pass being drawn, read once the game has set it up. */
	private static float[] cameraProjection = MatrixMath.identity();
	private static float[] cameraModelView = MatrixMath.identity();
	private static boolean cameraCaptured;
	/** Counts the world passes (two a frame with anaglyph 3D), so that per-pass work is done once however many stages there are. */
	private static int worldPass;
	private static Map<String, UniformValue> stageUniforms = Map.of();
	private static int stageUniformsPass = -1;
	private static boolean warnedAboutOpenStages;
	private static boolean warnedAboutGlError;
	/** The game drew without a texture while a stage's program was on: unit 0 holds white, and {@link #heldTexture} is what it had. */
	private static boolean textureHeld;
	private static int heldTexture;

	private PackHost() {
	}

	/** Whether a pack was asked for and has not failed: the world's depth is worth keeping for it. */
	static boolean active() {
		return PackChoice.chosen() != null && !failed;
	}

	/** The framebuffer the world is in: the pack's own while it has the world, otherwise {@code main}. */
	static int worldFramebuffer(RenderTarget main) {
		return worldFramebuffer != 0 ? worldFramebuffer : main.frameBufferId;
	}

	/** Whether the pack's own programs draw the terrain right now. */
	static boolean terrainActive() {
		return active() && runtime != null && runtime.usesGbuffers() && worldFramebuffer != 0;
	}

	/**
	 * The pack's program for a terrain pass, or null when the terrain must be drawn the usual way: no pack, a pack with no
	 * geometry programs, or one that just failed (which is also logged).
	 */
	static GlProgram<ChunkShaderInterface> terrainProgram(ChunkShaderOptions options) {
		if (PackShadow.isActive()) {
			return shadowTerrainProgram(options);
		}
		if (!terrainActive()) {
			return null;
		}
		try {
			return runtime.terrainPrograms().programFor(options);
		} catch (RuntimeException | StackOverflowError | LinkageError e) {
			fail(e);
			return null;
		}
	}

	/**
	 * The pack's {@code shadow} program for a pass of the shadow map, or null (and the map is turned off, not the pack) when it cannot
	 * be built.
	 */
	private static GlProgram<ChunkShaderInterface> shadowTerrainProgram(ChunkShaderOptions options) {
		PackShadow shadow = runtime == null ? null : runtime.shadow();
		if (shadow == null) {
			return null;
		}
		try {
			return runtime.terrainPrograms().shadowProgramFor(options);
		} catch (RuntimeException | StackOverflowError | LinkageError e) {
			shadow.failed(e);
			return null;
		}
	}

	/**
	 * Draws the shadow map of the frame, if the pack has one: the world's terrain seen from the sun or the moon, drawn once, before the
	 * game sets up the terrain of the camera. Never throws; a map that cannot be drawn is turned off and the pack goes on without it.
	 */
	static void shadowPass(WorldRenderer world, Entity camera, float tickDelta, Culler culler, boolean spectator) {
		if (!terrainActive() || failed || runtime == null || shadowDone || minecraft == null) {
			return;
		}
		PackShadow shadow = runtime.shadow();
		if (shadow == null || shadow.isDisabled() || GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) != worldFramebuffer) {
			return;
		}
		shadowDone = true;
		if (!cameraCaptured) {
			// The shadow camera's matrices replace the camera's while the map is drawn.
			readCamera();
		}
		long started = GpuTimers.hookStart();
		shadow.run(new PackShadow.Frame(minecraft, world, camera, culler, tickDelta, spectator, environment,
			ShadowView.of(environment, constants), runtime, worldPass, PackHost::stageUniforms), shadowInterval());
		// What a stage was told before this (a prepare pass) describes the map that was there then, not the one that is now.
		stageUniformsPass = -1;
		GpuTimers.hookEnd(SHADOW_HOOK, started);
	}

	/** Every how many frames the shadow map is drawn, as the player chose; 1 draws it every frame. */
	private static int shadowInterval() {
		return ClientConfig.get(VisualOptions.SHADOW_REUSE) ? ClientConfig.get(VisualOptions.SHADOW_REUSE_FRAMES) : 1;
	}

	/**
	 * The shadow camera the map in the textures was drawn from, seen from the camera now: what the pack's matrices must describe so
	 * that what it looks up in the map is right. Null without a map, and then the matrices are those of this frame's own shadow camera.
	 */
	private static ShadowView shadowMapView() {
		PackRuntime current = runtime;
		PackShadow shadow = current == null ? null : current.shadow();
		return shadow == null ? null : shadow.mapViewFrom(environment.cameraX(), environment.cameraY(), environment.cameraZ());
	}

	/** What the pack's uniforms say about the frame while the shadow map is drawn: the player's camera, not the shadow camera. */
	static FrameState cameraFrame() {
		return terrainFrame(cameraProjection, cameraModelView);
	}

	/**
	 * What the terrain program is told about the frame. The matrices are the ones the terrain is drawn with, so what the
	 * pack computes from them is right for this frame; the previous matrices are those of the frame before. The clock is this
	 * frame's, the same the passes after the world see.
	 */
	static FrameState terrainFrame(float[] projection, float[] modelView) {
		return new FrameState(worldWidth, worldHeight, projection, modelView,
			previousProjection == null ? projection : previousProjection,
			previousModelView == null ? modelView : previousModelView,
			clock, worldTime, environment, constants, customUniforms, shadowMapView());
	}

	/**
	 * Starts the world of a frame: when the pack has geometry programs, binds the framebuffer they draw into. Call right
	 * before the game clears the screen for the world.
	 */
	static void beginWorld(Minecraft minecraft, float tickDelta, boolean newFrame) {
		worldFramebuffer = 0;
		STAGES.clear();
		entityColor = NO_ENTITY_COLOR;
		textureHeld = false;
		cameraCaptured = false;
		worldPass++;
		PackHost.minecraft = minecraft;
		PackChoice.ensureStartup(minecraft);
		if (newFrame) {
			shadowDone = false;
		}
		RenderTarget main = minecraft.getRenderTarget();
		if (!active() || main == null || main.frameBufferId < 0 || main.width < 1 || main.height < 1) {
			return;
		}
		try {
			if (runtime == null) {
				runtime = loadKeepingGlState(minecraft);
			}
			if (newFrame) {
				GpuTimers.beginFrame();
				GpuTimers.mark(WORLD_LABEL);
				beginFrame(minecraft, tickDelta, main);
			}
			if (!runtime.usesGbuffers()) {
				return;
			}
			drainGlErrors();
			int framebuffer;
			GlSnapshot snapshot = GlSnapshot.takeForPasses(PackRuntime.MAX_UNITS);
			try {
				GpuTimers.mark("gbuffer clears");
				framebuffer = runtime.beginWorld(main.width, main.height);
			} finally {
				snapshot.restore();
			}
			checkNoGlError("making the world's framebuffer");
			GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
			GpuTimers.mark(WORLD_LABEL);
			worldFramebuffer = framebuffer;
			worldWidth = main.width;
			worldHeight = main.height;
		} catch (IOException | RuntimeException | StackOverflowError | LinkageError e) {
			fail(e);
		}
	}

	/**
	 * The world is drawn and the HUD not yet: gives the main framebuffer back. A pack that failed or cannot show the world
	 * has what was drawn copied over first. Call before {@link #run}.
	 */
	static void endWorld(RenderTarget main) {
		if (worldFramebuffer == 0) {
			return;
		}
		closeStages();
		worldFramebuffer = 0;
		if (main == null) {
			return;
		}
		GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, main.frameBufferId);
		if (runtime == null) {
			return;
		}
		if (failed || !SceneDepth.ready()) {
			try {
				runtime.showWorldWithoutPack(main.frameBufferId);
			} catch (RuntimeException e) {
				LOGGER.warn("Shader pack '{}': the world could not be copied to the screen", PackChoice.chosen(), e);
			}
			GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, main.frameBufferId);
		}
		if (failed) {
			discard();
		}
	}

	/**
	 * Draws the pack over the picture in {@code main}. Call with the GL state saved, only on a frame whose world
	 * was drawn ({@link SceneDepth#ready()}).
	 */
	static void run(Minecraft minecraft, RenderTarget main) {
		if (!active()) {
			return;
		}
		if (runtime == null) {
			// The pack is read when the world starts, before anything is drawn with it; if that did not happen it cannot be run.
			return;
		}
		try {
			// Errors raised before this are not the pack's; and the game logs any that are still pending, every frame.
			drainGlErrors();
			GpuTimers.mark("pack setup");
			runtime.render(main.frameBufferId, main.width, main.height, frameState(minecraft, main));
			checkNoGlError("drawing it");
			GpuTimers.mark(GUI_LABEL);
		} catch (RuntimeException | StackOverflowError | LinkageError e) {
			fail(e);
		}
	}

	private static void checkNoGlError(String doing) {
		int error = GL11.glGetError();
		if (error != GL11.GL_NO_ERROR) {
			drainGlErrors();
			throw new IllegalStateException("OpenGL reported error 0x" + Integer.toHexString(error) + " while " + doing);
		}
	}

	/** Whether the pack has the world's framebuffer, from when the world starts until the HUD. */
	static boolean holdsWorld() {
		return worldFramebuffer != 0;
	}

	/**
	 * The game has cleared the world and set the camera up, and draws the sky next: remembers the camera's matrices for the programs
	 * of the stages and runs the pack's prepare passes. Never throws.
	 */
	static void captureCamera() {
		if (!terrainActive()) {
			return;
		}
		try {
			readCamera();
			if (runtime.hasPrepare() && !failed && GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) == worldFramebuffer) {
				// The passes bind their own framebuffers, textures and programs, and draw over the matrices.
				GlSnapshot snapshot = GlSnapshot.takeForPasses(PackRuntime.MAX_UNITS);
				try {
					runtime.beginGeometry(PackHost::stageUniforms);
				} finally {
					snapshot.restore();
				}
			}
		} catch (RuntimeException | StackOverflowError | LinkageError e) {
			fail(e);
		}
	}

	/**
	 * The opaque geometry (terrain, entities, particles, weather) is drawn and the translucent terrain is next: the pack keeps the
	 * depth so far and runs its deferred passes. Never throws.
	 */
	static void beginTranslucents() {
		if (!terrainActive() || failed || GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) != worldFramebuffer) {
			return;
		}
		try {
			// The passes bind their own framebuffers, textures and programs, and draw over the matrices.
			GlSnapshot snapshot = GlSnapshot.takeForPasses(PackRuntime.MAX_UNITS);
			try {
				runtime.beginTranslucents(PackHost::stageUniforms);
			} finally {
				snapshot.restore();
			}
		} catch (RuntimeException | StackOverflowError | LinkageError e) {
			fail(e);
		}
	}

	/** The game is about to draw {@code stage}: with the pack's program for it, when it has one. Never throws. */
	static void enterStage(GeometryStage stage) {
		// The shadow map's own program is on while its entities are drawn: the stages of the game's drawing do not switch it.
		if (!terrainActive() || PackShadow.isActive()) {
			return;
		}
		long started = GpuTimers.hookStart();
		try {
			StageProgram program = runtime.stagePrograms().programFor(stage);
			STAGES.push(stage, program);
			activate(program);
			GpuTimers.hookEnd(STAGE_HOOK, started);
			GpuTimers.mark(stage.name());
		} catch (RuntimeException | StackOverflowError | LinkageError e) {
			fail(e);
		}
	}

	/** {@code stage} is drawn: back to what was being drawn around it, or to the game's own drawing. Never throws. */
	static void exitStage(GeometryStage stage) {
		if (PackShadow.isActive() || !STAGES.exit(stage) || runtime == null || worldFramebuffer == 0) {
			return;
		}
		long started = GpuTimers.hookStart();
		try {
			// A pack that failed in the middle of a stage still has the world: it goes back to the game's own drawing at once.
			StageProgram outer = failed ? null : STAGES.top().map(StageStack.Frame::payload).orElse(null);
			activate(outer);
			GpuTimers.hookEnd(STAGE_HOOK, started);
			if (GpuTimers.ENABLED) {
				GpuTimers.mark(STAGES.top().map(frame -> frame.stage().name()).orElse(WORLD_LABEL));
			}
		} catch (RuntimeException | StackOverflowError | LinkageError e) {
			fail(e);
		}
	}

	/**
	 * The game turned the texture of unit 0 on or off ({@code GlStateManager}). With the texture off the game draws vertex colours
	 * only, but a program reads its texture whatever the game says, and would read whatever was left bound (the font of a name
	 * tag, the skin of a mob): while a stage's program is on, a white texel is bound instead and the texture comes back when it is
	 * turned on again. Never throws.
	 */
	static void textureToggled(boolean enabled) {
		if (!textureHeld && STAGES.isEmpty()) {
			return;
		}
		long started = GpuTimers.hookStart();
		try {
			if (GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE) == GL13.GL_TEXTURE0) {
				if (enabled) {
					giveTextureBack();
				} else {
					holdTextureBack();
				}
			}
			GpuTimers.hookEnd(TEXTURE_HOOK, started);
		} catch (RuntimeException | StackOverflowError | LinkageError e) {
			fail(e);
		}
	}

	private static void holdTextureBack() {
		boolean programIsOn = STAGES.top().map(StageStack.Frame::payload).orElse(null) != null;
		if (textureHeld || failed || runtime == null || worldFramebuffer == 0 || !programIsOn) {
			return;
		}
		heldTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
		// Through the game's own binding, so what it believes is bound stays true.
		GlStateManager.bindTexture(runtime.dummies().white);
		textureHeld = true;
	}

	private static void giveTextureBack() {
		if (!textureHeld) {
			return;
		}
		textureHeld = false;
		// A texture the game bound in the meantime has the last word.
		if (runtime != null && GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D) == runtime.dummies().white) {
			GlStateManager.bindTexture(heldTexture);
		}
	}

	/**
	 * The game is drawing a mob tinted ({@code red}, {@code green}, {@code blue} and how much of it, {@code alpha}: red when hurt) or,
	 * with all zeros, untinted. The game does it with a texture combiner that a program ignores, so the program is given the tint
	 * ({@code entityColor}) and keeps it for every program switched on until the next call. Never throws.
	 */
	static void setEntityColor(float red, float green, float blue, float alpha) {
		// The shadow map's entities are drawn without a tint: a hurt mob casts the same shadow.
		if (!terrainActive() || PackShadow.isActive()) {
			return;
		}
		entityColor = red == 0.0F && green == 0.0F && blue == 0.0F && alpha == 0.0F ? NO_ENTITY_COLOR : new float[] {red, green, blue, alpha};
		try {
			StageProgram program = STAGES.top().map(StageStack.Frame::payload).orElse(null);
			if (program != null) {
				program.setEntityColor(entityColor);
			}
		} catch (RuntimeException | StackOverflowError | LinkageError e) {
			fail(e);
		}
	}

	/** See {@link StageStateOverride#isBlendLocked}; asked by every blending call of the game, so it only reads a flag. */
	static boolean isBlendLocked() {
		return STATE_OVERRIDE.isBlendLocked();
	}

	/** See {@link StageStateOverride#isAlphaTestLocked}. */
	static boolean isAlphaTestLocked() {
		return STATE_OVERRIDE.isAlphaTestLocked();
	}

	/** Switches the pack's program for a stage on, or the game's own drawing when {@code program} is null. */
	private static void activate(StageProgram program) {
		// What the program before asked of the blending and the alpha test goes first, whatever comes next.
		STATE_OVERRIDE.restore();
		// Something else (the game's outline passes) may have the framebuffer: the world's program must not reach it. The program
		// is context state and not the framebuffer's, so letting it go does not depend on who has the framebuffer.
		boolean worldIsBound = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) == worldFramebuffer;
		if (program == null || !worldIsBound) {
			GL20.glUseProgram(0);
			if (worldIsBound) {
				runtime.resetDrawBuffers();
			}
			return;
		}
		program.activate(runtime, worldPass, PackHost::stageUniforms);
		program.setEntityColor(entityColor);
		STATE_OVERRIDE.apply(program.state());
	}

	/** The values of the uniforms the stages' programs share, worked out once per world pass from the camera's matrices. */
	private static Map<String, UniformValue> stageUniforms() {
		if (stageUniformsPass != worldPass) {
			if (!cameraCaptured) {
				readCamera();
			}
			stageUniforms = Uniforms.compute(terrainFrame(cameraProjection, cameraModelView));
			stageUniformsPass = worldPass;
		}
		return stageUniforms;
	}

	private static void readCamera() {
		float[] projection = new float[MATRIX_SIZE];
		float[] modelView = new float[MATRIX_SIZE];
		GL11.glGetFloatv(GL11.GL_PROJECTION_MATRIX, projection);
		GL11.glGetFloatv(GL11.GL_MODELVIEW_MATRIX, modelView);
		cameraProjection = projection;
		cameraModelView = modelView;
		cameraCaptured = true;
	}

	/**
	 * The world is over: no program of a stage (not even one the game never left, which should not happen) may stay for the HUD,
	 * and the first GL error of the world is said once, since a stage's draw that the driver refuses leaves nothing else to see.
	 */
	private static void closeStages() {
		int error = GL11.glGetError();
		if (error != GL11.GL_NO_ERROR && !warnedAboutGlError) {
			warnedAboutGlError = true;
			LOGGER.warn("Shader pack '{}': OpenGL reported error 0x{} while the world was drawn with the pack's programs (the first one is "
				+ "logged; it may come from any draw of the world)", PackChoice.chosen(), Integer.toHexString(error));
		}
		if (!STAGES.isEmpty() && !warnedAboutOpenStages) {
			warnedAboutOpenStages = true;
			LOGGER.warn("Shader pack '{}': the world ended with {} stage(s) still being drawn", PackChoice.chosen(), STAGES.size());
		}
		STAGES.clear();
		STATE_OVERRIDE.restore();
		if (GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE) == GL13.GL_TEXTURE0) {
			giveTextureBack();
		}
		textureHeld = false;
		GL20.glUseProgram(0);
		if (runtime != null && GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) == worldFramebuffer) {
			runtime.resetDrawBuffers();
		}
	}

	/** For code the game calls while it draws (the terrain program's interface), which must not throw: turns the pack off. */
	static void failDuringDraw(Throwable cause) {
		fail(cause);
	}

	/**
	 * Turns the pack off, saying why once. The pack's GL objects go now, unless the world is being drawn into them, in which
	 * case {@link #endWorld} frees them when it is over.
	 */
	private static void fail(Throwable cause) {
		if (failed) {
			return;
		}
		// Log first: nothing that goes wrong while cleaning up may hide why the pack was turned off.
		failed = true;
		PackChoice.reportProblem(cause);
		LOGGER.error("Shader pack '{}' turned off: {}", PackChoice.chosen(), cause.getMessage(), cause);
		drainGlErrors();
		if (worldFramebuffer == 0) {
			discard();
		}
	}

	/** Reads and clears the pending GL errors, a few at most (a lost context reports one for ever). */
	private static void drainGlErrors() {
		for (int i = 0; i < MAX_ERRORS_DRAINED && GL11.glGetError() != GL11.GL_NO_ERROR; i++) {
			// Nothing to do with them.
		}
	}

	private static void discard() {
		try {
			release();
		} catch (RuntimeException e) {
			LOGGER.warn("Shader pack '{}' could not be released cleanly", PackChoice.chosen(), e);
			runtime = null;
		}
	}

	private static PackRuntime load(Minecraft minecraft) throws IOException {
		GlDiagnostics.logOnce(LOGGER);
		PackRuntime loaded = PackRuntime.load(PackChoice.folder(minecraft), PackChoice.chosen());
		LOGGER.info("Shader pack '{}' ready: {} full-screen passes{}", loaded.name(), loaded.passCount(),
			loaded.usesGbuffers() ? ", and its own programs for the terrain" : "");
		return loaded;
	}

	/** Reading the pack makes textures and leaves one bound: the game's own idea of what is bound must stay true. */
	private static PackRuntime loadKeepingGlState(Minecraft minecraft) throws IOException {
		GlSnapshot snapshot = GlSnapshot.takeForPasses(PackRuntime.MAX_UNITS);
		try {
			return load(minecraft);
		} finally {
			snapshot.restore();
		}
	}

	/**
	 * What the frame is, worked out once when its world starts. The environment and the pack's own uniforms only colour the
	 * picture, so if reading them goes wrong the frame is drawn without them (said once) and the pack is kept.
	 */
	private static void beginFrame(Minecraft minecraft, float tickDelta, RenderTarget main) {
		advanceClock();
		worldTime = minecraft.world == null ? 0L : minecraft.world.getTimeOfDay();
		constants = runtime.constants();
		try {
			environment = ENVIRONMENT.capture(minecraft, tickDelta, constants, clock.frameTime(), runtime.centerDepth());
		} catch (RuntimeException e) {
			warnOnce("reading the world", e);
			environment = Environment.NEUTRAL;
		}
		try {
			customUniforms = evaluateCustomUniforms(main.width, main.height, ENVIRONMENT.viewRotation(minecraft, tickDelta));
		} catch (RuntimeException e) {
			warnOnce("working out its own uniforms", e);
			customUniforms = Map.of();
		}
	}

	private static void warnOnce(String doing, RuntimeException cause) {
		if (!warnedAboutFrameData) {
			warnedAboutFrameData = true;
			LOGGER.warn("Shader pack '{}': trouble {}; the frame is drawn without that information", PackChoice.chosen(), doing, cause);
		}
	}

	/**
	 * The clock moves once per frame, when the world starts, so the terrain and the passes that follow it see the same frame
	 * counter: a pack that shifts the picture by a different amount each frame (anti-aliasing) takes it back out by the same one.
	 */
	private static void advanceClock() {
		long now = System.nanoTime();
		clock = clock.advance(lastFrameNanos < 0 ? 0 : now - lastFrameNanos);
		lastFrameNanos = now;
	}

	/** What the pack's own uniforms are this frame. They read numbers that do not depend on the camera's matrices. */
	/**
	 * {@code view} is the turn of the player's view, which is all of the camera that is known before the world is drawn; the
	 * projection is the one of the last world pass (the identity until there was one), which only changes with the field of view.
	 */
	private static Map<String, UniformValue> evaluateCustomUniforms(int width, int height, float[] view) {
		float[] identity = MatrixMath.identity();
		FrameState frame = new FrameState(width, height, cameraProjection, view, identity, identity, clock, worldTime, environment,
			constants);
		return runtime.customUniforms().evaluate(Uniforms.scalars(frame), clock.frameTime());
	}

	private static FrameState frameState(Minecraft minecraft, RenderTarget main) {
		float[] projection = SceneDepth.projectionMatrix();
		float[] modelView = SceneDepth.modelViewMatrix();
		FrameState state = new FrameState(main.width, main.height, projection, modelView,
			previousProjection == null ? projection : previousProjection,
			previousModelView == null ? modelView : previousModelView,
			clock, worldTime, environment, constants, customUniforms, shadowMapView());
		previousProjection = projection;
		previousModelView = modelView;
		return state;
	}

	/** Frees the pack's GL objects. Needs the GL context; harmless when nothing was loaded. */
	static void release() {
		if (runtime != null) {
			runtime.release();
			runtime = null;
		}
	}

	/** Whether a pack is chosen, was read and is being drawn. */
	static boolean running() {
		return active() && runtime != null;
	}

	/**
	 * Changes the pack in use, now: frees the one there is, reads {@code name} (null for none) and meshes the terrain again, because
	 * the ids of blocks and the rest of what a pack reads are inside the meshes. Call from the client thread while no world is being
	 * drawn, as a screen's button does. A pack that cannot be read is turned off with its problem kept for the screen, and what is
	 * remembered for the next session is then no pack.
	 */
	static void select(Minecraft minecraft, String name) {
		PackChoice.ensureStartup(minecraft);
		if (worldFramebuffer != 0) {
			LOGGER.warn("A shader pack cannot be changed while the world is being drawn");
			return;
		}
		// The old pack goes first: freeing it clears the block ids, which the new one publishes as it is read, and the buffers of two
		// packs are never in memory together.
		discard();
		resetPerPackState();
		failed = false;
		String wanted = PackChoiceFile.validName(name).orElse(null);
		PackChoice.choose(wanted);
		if (wanted != null) {
			try {
				runtime = loadKeepingGlState(minecraft);
			} catch (IOException | RuntimeException | StackOverflowError | LinkageError e) {
				fail(e);
			}
		}
		boolean works = wanted != null && !failed;
		PackChoice.remember(works ? wanted : null);
		PackTerrain.setPackMeshes(works);
		if (minecraft.world != null && minecraft.worldRenderer != null) {
			minecraft.worldRenderer.reload();
		}
	}

	/** What the pack before left in the host's memory means nothing to the next one. */
	private static void resetPerPackState() {
		STAGES.clear();
		STATE_OVERRIDE.restore();
		entityColor = NO_ENTITY_COLOR;
		textureHeld = false;
		cameraCaptured = false;
		shadowDone = false;
		stageUniforms = Map.of();
		stageUniformsPass = -1;
		customUniforms = Map.of();
		constants = PackConstants.defaults();
		environment = Environment.NEUTRAL;
		ENVIRONMENT.forget();
		previousProjection = null;
		previousModelView = null;
		clock = FrameClock.START;
		lastFrameNanos = -1;
		warnedAboutFrameData = false;
		warnedAboutOpenStages = false;
		warnedAboutGlError = false;
	}
}
