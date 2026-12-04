package me.hazch.pvpclient.visual.post;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import me.hazch.pvpclient.visual.shaderpack.ShaderPack;
import me.hazch.pvpclient.visual.shaderpack.gbuffers.GeometryProgramChoice;
import me.hazch.pvpclient.visual.shaderpack.option.OptionValues;
import me.hazch.pvpclient.visual.shaderpack.pipeline.DrawBuffers;
import me.hazch.pvpclient.visual.shaderpack.pipeline.Environment;
import me.hazch.pvpclient.visual.shaderpack.pipeline.PackConstants;
import me.hazch.pvpclient.visual.shaderpack.pipeline.SamplerNames;
import me.hazch.pvpclient.visual.shaderpack.pipeline.ShadowReuse;
import me.hazch.pvpclient.visual.shaderpack.pipeline.ShadowSettings;
import me.hazch.pvpclient.visual.shaderpack.pipeline.ShadowView;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformKind;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue;
import me.hazch.pvpclient.visual.shaderpack.properties.ShaderProperties;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.Culler;
import net.minecraft.client.render.block.BlockLayer;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.texture.Texture;
import net.minecraft.client.render.texture.TextureAtlas;
import net.minecraft.client.render.world.WorldRenderer;
import net.minecraft.entity.Entity;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.embeddedt.embeddium.impl.gl.device.RenderDevice;
import org.embeddedt.embeddium.impl.render.terrain.SimpleWorldRenderer;
import org.embeddedt.embeddium.impl.render.viewport.Viewport;
import org.embeddedt.embeddium.impl.render.viewport.ViewportProvider;
import org.embeddedt.embeddium.impl.render.viewport.frustum.SimpleFrustum;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.taumc.celeritas.impl.extensions.RenderGlobalExtension;
import org.taumc.celeritas.impl.render.terrain.CeleritasWorldRenderer;
import org.taumc.celeritas.impl.render.terrain.PrimitiveRenderSectionManager;

/**
 * The shadow map of a shader pack: the terrain seen from the sun or the moon, drawn into {@code shadowtex0}, {@code shadowtex1}
 * and the {@code shadowcolor} buffers with the pack's own {@code shadow} program, once a frame before the terrain of the camera is
 * set up. Celeritas has the pass built in (a second list of visible sections for a second viewport); it only has to be asked, and
 * told when it is inside the pass ({@link #isActive}).
 *
 * <p>A failure here never takes the pack down: the shadow map is switched off, with the reason in the log, and the samplers
 * that read it get the stand-ins of a map with nothing in it (everything lit).
 *
 * <p>The terrain casts shadows, and so do the entities and block entities ({@link PackShadowEntities}) unless the pack leaves them out.
 */
final class PackShadow {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Visual");
	private static final String PROGRAM = "shadow";
	/** The sampler declarations that mean a program reads a shadow map. The gaps are bounded: the text is a downloaded pack's. */
	private static final Pattern READS_SHADOW = Pattern.compile(
		"\\buniform\\s{1,16}sampler2D(?:Shadow)?\\s{1,16}(?:shadowtex[01]|shadowcolor[01]?|shadow|watershadow)\\b");
	private static final int NO_COLOR_BUFFERS = 0;
	private static final int FIRST_UNIT = GL13.GL_TEXTURE0;

	/** True from when the map's section lists are updated until the last layer is drawn: Celeritas's hooks answer from it. */
	private static volatile boolean active;
	/** What the chunk renderer tells apart from the camera's own drawing when it keeps the draw commands of a region. */
	private static final Object VIEW = new Object();

	private final ShadowSettings settings;
	private final int colorCount;
	/** The entities' part of the map, or null when the pack has none of it. */
	private final PackShadowEntities entities;
	/** What decides which frames draw the map and which keep the last one, and where the one that is kept was drawn from. */
	private final ShadowReuse reuse = new ShadowReuse();
	private PackShadowTargets targets;
	private boolean disabled;
	private VarHandle frameCounter;
	/** Whether the game's own drawing ran during this frame's map, which leaves its copy of the GL state needing to agree with GL again. */
	private boolean gameStateTouched;

	private PackShadow(ShadowSettings settings, int colorCount, PackShadowEntities entities) {
		this.settings = settings;
		this.colorCount = colorCount;
		this.entities = entities;
	}

	/** Whether Celeritas is inside the shadow pass; asked by its hooks, so it only reads a flag. */
	static boolean isActive() {
		return active;
	}

	/** Stands for the shadow camera where Celeritas keeps what it computed for the camera of a region. */
	static Object view() {
		return VIEW;
	}

	/**
	 * The shadow map of a pack, or null when the pack has no use for one: no {@code shadow} program, or no program that reads what
	 * it draws.
	 *
	 * @param sources the text of every program of the pack, options applied
	 * @param built   where the programs that are made are added as soon as they exist, for the caller to free if loading fails later
	 */
	static PackShadow create(ShaderPack pack, OptionValues values, Map<String, String> macros, List<String> sources, PackConstants constants,
			ShaderProperties properties, List<PackProgram> built) {
		if (!GeometryProgramChoice.hasBothShaders(pack, PROGRAM)) {
			return null;
		}
		if (sources.stream().noneMatch(source -> READS_SHADOW.matcher(source).find())) {
			LOGGER.info("Shader pack {}: no program reads a shadow map, so none is drawn", pack.name());
			return null;
		}
		DrawBuffers draw = DrawBuffers.parseGeometry(pack.source(PROGRAM + ".fsh", values), macros);
		int highest = draw.targets().stream().mapToInt(Integer::intValue).max().orElse(-1);
		int colors = Math.min(highest + 1, PackShadowTargets.MAX_COLORS);
		PackShadowEntities entities = PackShadowEntities.create(pack, values, macros, properties, built);
		return new PackShadow(ShadowSettings.of(constants), Math.max(colors, NO_COLOR_BUFFERS), entities);
	}

	ShadowSettings settings() {
		return settings;
	}

	/** Whether the map is drawn and finished, and not being drawn now: what a sampler may read. */
	boolean isReadable() {
		return !disabled && !active && targets != null && targets.isReady();
	}

	/**
	 * The texture a sampler of this name reads from the shadow map, or 0 when it is not a shadow map or there is none to read
	 * (the caller then gives it its stand-in). A {@code sampler2DShadow} gets the copy set up for comparison.
	 */
	int textureFor(PackProgram.Uniform uniform, PackDummies dummies) {
		if (!isReadable()) {
			return 0;
		}
		var depth = SamplerNames.shadowDepthIndex(uniform.name());
		if (depth.isPresent()) {
			return targets.depthTexture(depth.getAsInt(), uniform.kind() == UniformKind.SAMPLER_2D_SHADOW);
		}
		var color = SamplerNames.shadowColorIndex(uniform.name());
		if (color.isPresent()) {
			int texture = targets.colorTexture(color.getAsInt());
			// A buffer the pack's shadow program never writes holds what it was cleared to.
			return texture != 0 ? texture : dummies.white;
		}
		return 0;
	}

	/** Points the shadow program that is about to draw at the map's colour buffers. */
	void useDrawBuffers(int[] slots) {
		targets.useDrawBuffers(slots);
	}

	/**
	 * The camera the map in the textures was drawn from, seen from these eyes: what the pack's matrices have to say while it is
	 * read, which for a map kept from an earlier frame is not this frame's camera. Null when there is no map to read.
	 */
	ShadowView mapViewFrom(double x, double y, double z) {
		return isReadable() ? reuse.mapSeenFrom(x, y, z) : null;
	}

	/** What is needed to draw the map of one frame. */
	record Frame(Minecraft minecraft, WorldRenderer world, Entity camera, Culler culler, float tickDelta, boolean spectator,
			Environment environment, ShadowView view, PackRuntime runtime, int worldPass, Supplier<Map<String, UniformValue>> uniforms) {
	}

	/**
	 * Draws the shadow map of a frame, once, before the game sets up the terrain of the camera, unless the map of an earlier frame
	 * can stand in for it (see {@link ShadowReuse}). Restores the GL state it changes, and never throws: anything that goes wrong
	 * switches the map off.
	 *
	 * @param interval the map is drawn every this many frames; 1 draws it every frame
	 */
	void run(Frame frame, int interval) {
		if (disabled) {
			return;
		}
		if (targets != null && targets.isReady() && reuse.canReuse(frame.minecraft().world, frame.view(), interval)) {
			// The frames drawn after this one are the world's, not the map's.
			GpuTimers.mark(PackHost.WORLD_LABEL);
			return;
		}
		GlSnapshot snapshot = null;
		gameStateTouched = false;
		try {
			drainGlErrors();
			snapshot = GlSnapshot.takeForPasses(PackRuntime.MAX_UNITS);
			if (targets == null) {
				targets = PackShadowTargets.create(settings.resolution(), colorCount);
				LOGGER.info("Shadow map {}x{} ready ({} colour buffer(s), reaching {} blocks)", settings.resolution(), settings.resolution(),
					colorCount, settings.distance());
			}
			drawMap(frame);
			checkNoGlError();
			reuse.drew(frame.minecraft().world, frame.view());
		} catch (RuntimeException | StackOverflowError | LinkageError e) {
			disable(e);
		} finally {
			active = false;
			if (snapshot != null) {
				restore(snapshot);
			}
		}
	}

	private void drawMap(Frame frame) {
		CeleritasWorldRenderer renderer = ((RenderGlobalExtension) (Object) frame.world()).sodium$getWorldRenderer();
		PrimitiveRenderSectionManager sections = renderer.getRenderSectionManager();
		if (sections == null || !sections.hasShadowPass()) {
			throw new IllegalStateException("Celeritas was made without a shadow pass (its section manager has none)");
		}
		Environment environment = frame.environment();
		Vector3d eyes = new Vector3d(environment.cameraX(), environment.cameraY(), environment.cameraZ());
		Viewport cameraViewport = ((ViewportProvider) (Object) frame.culler()).sodium$createViewport();
		Viewport shadowViewport = new Viewport(
			new SimpleFrustum(new FrustumIntersection(new Matrix4f().set(frame.view().viewProjection()))), eyes);
		var cameraState = CeleritasWorldRenderer.captureCameraState(frame.tickDelta());
		int frameNumber = celeritasFrame(frame.world());

		targets.invalidate();
		active = true;
		if (!sections.isInShadowPass()) {
			throw new IllegalStateException("Celeritas does not ask the pack whether it is inside the shadow pass (the hook did not apply)");
		}
		GpuTimers.mark("shadow: sections");
		setupShadowSections(renderer, cameraViewport, shadowViewport, cameraState, frameNumber, frame.spectator());

		GpuTimers.mark("shadow: draw");
		targets.bindForDrawing();
		GL11.glEnable(GL11.GL_DEPTH_TEST);
		GL11.glDepthFunc(GL11.GL_LEQUAL);
		GL11.glDepthMask(true);
		bindAtlas(frame.minecraft());
		drawLayers(frame, renderer);
		targets.finishDrawing();
		GpuTimers.mark(PackHost.WORLD_LABEL);
	}

	/**
	 * Celeritas only lets its device be used from inside "managed code", which its own world renderer mixin opens around every call
	 * it makes ({@code setupTerrain}, {@code render}); this call is ours, so the scope is opened here the same way. The layers drawn
	 * afterwards go through that mixin and need nothing.
	 */
	private static void setupShadowSections(CeleritasWorldRenderer renderer, Viewport cameraViewport, Viewport shadowViewport,
			SimpleWorldRenderer.CameraState cameraState, int frameNumber, boolean spectator) {
		RenderDevice.enterManagedCode();
		try {
			renderer.setupShadowTerrain(cameraViewport, shadowViewport, cameraState, frameNumber, spectator);
		} finally {
			RenderDevice.exitManagedCode();
		}
	}

	/** The block atlas is what the terrain's vertices read; the game binds it before drawing the terrain, which has not happened yet. */
	private static void bindAtlas(Minecraft minecraft) {
		Texture atlas = minecraft.getTextureManager().get(TextureAtlas.BLOCKS_LOCATION);
		GL13.glActiveTexture(FIRST_UNIT);
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, atlas.getGlId());
	}

	private void drawLayers(Frame frame, CeleritasWorldRenderer renderer) {
		// The shadow camera's matrices are the ones Celeritas reads: it takes them from the fixed-function stack, like the game's own.
		int matrixMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
		GL11.glMatrixMode(GL11.GL_PROJECTION);
		GL11.glPushMatrix();
		GL11.glMatrixMode(GL11.GL_MODELVIEW);
		GL11.glPushMatrix();
		try {
			GL11.glMatrixMode(GL11.GL_PROJECTION);
			GL11.glLoadMatrixf(frame.view().projection());
			GL11.glMatrixMode(GL11.GL_MODELVIEW);
			// The terrain's offsets are relative to the player's feet, and the shadow camera takes positions relative to the eyes.
			GL11.glLoadMatrixf(frame.view().modelViewFromFeet(frame.camera().getEyeHeight()));

			render(frame, BlockLayer.SOLID);
			render(frame, BlockLayer.CUTOUT_MIPPED);
			renderWithoutMipmaps(frame, BlockLayer.CUTOUT);
			drawEntities(frame, renderer);
			// What casts a shadow without being translucent is the map as it is now.
			targets.keepOpaqueDepth();
			render(frame, BlockLayer.TRANSLUCENT);
		} finally {
			GL11.glMatrixMode(GL11.GL_MODELVIEW);
			GL11.glPopMatrix();
			GL11.glMatrixMode(GL11.GL_PROJECTION);
			GL11.glPopMatrix();
			GL11.glMatrixMode(matrixMode);
		}
	}

	/** The entities and block entities cast their shadows with the terrain's opaque ones: before the translucent terrain is added. */
	private void drawEntities(Frame frame, CeleritasWorldRenderer renderer) {
		if (entities != null && !entities.isDisabled()) {
			gameStateTouched |= entities.draw(frame, renderer, frame.runtime(), frame.worldPass(), frame.uniforms(), this::useDrawBuffers);
			GpuTimers.mark("shadow: draw");
		}
	}

	private static void render(Frame frame, BlockLayer layer) {
		frame.world().render(layer, frame.tickDelta(), 0, frame.camera());
	}

	/** The game draws {@link BlockLayer#CUTOUT} from an atlas without mipmaps, so that the alpha test is crisp at a distance. */
	private static void renderWithoutMipmaps(Frame frame, BlockLayer layer) {
		int minFilter = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER);
		int magFilter = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
		try {
			render(frame, layer);
		} finally {
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, minFilter);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, magFilter);
		}
	}

	/**
	 * Back to the state the game had. The lightmap's unit was bound through the game's own binding while the layers were drawn, so
	 * once the raw state is back the game is told what is bound there, and its cache stays true.
	 */
	private void restore(GlSnapshot snapshot) {
		try {
			snapshot.restore();
			if (gameStateTouched) {
				GameGlScope.syncCache();
			} else {
				int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
				GlStateManager.activeTexture(GL13.GL_TEXTURE1);
				GlStateManager.bindTexture(GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D));
				GlStateManager.activeTexture(active);
			}
		} catch (RuntimeException e) {
			LOGGER.warn("The GL state could not be put back after the shadow map", e);
		}
	}

	/** The frame number Celeritas stamps its section searches with, which the camera's own search is about to use. */
	private int celeritasFrame(WorldRenderer world) {
		try {
			if (frameCounter == null) {
				frameCounter = MethodHandles.privateLookupIn(WorldRenderer.class, MethodHandles.lookup())
					.findVarHandle(WorldRenderer.class, "frame", int.class);
			}
			return (int) frameCounter.get(world);
		} catch (ReflectiveOperationException | RuntimeException e) {
			throw new IllegalStateException("The frame counter of Celeritas's world renderer could not be read: " + e, e);
		}
	}

	private static void drainGlErrors() {
		for (int i = 0; i < 16 && GL11.glGetError() != GL11.GL_NO_ERROR; i++) {
			// Not ours.
		}
	}

	private static void checkNoGlError() {
		int error = GL11.glGetError();
		if (error != GL11.GL_NO_ERROR) {
			drainGlErrors();
			throw new IllegalStateException("OpenGL reported error 0x" + Integer.toHexString(error) + " while the shadow map was drawn");
		}
	}

	private void disable(Throwable cause) {
		if (!disabled) {
			disabled = true;
			LOGGER.error("Shadow map turned off (the pack goes on without it): {}", cause.getMessage(), cause);
		}
		if (targets != null) {
			targets.invalidate();
		}
	}

	/** Called by the terrain program's builder when it cannot make the pack's shadow program: the pass that is running is wasted. */
	void failed(Throwable cause) {
		disable(cause);
	}

	boolean isDisabled() {
		return disabled;
	}

	void release() {
		active = false;
		if (entities != null) {
			entities.delete();
		}
		if (targets != null) {
			targets.delete();
			targets = null;
		}
	}
}
