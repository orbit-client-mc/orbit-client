package me.hazch.pvpclient.visual.post;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import me.hazch.pvpclient.visual.shaderpack.ShaderPack;
import me.hazch.pvpclient.visual.shaderpack.option.OptionValues;
import me.hazch.pvpclient.visual.shaderpack.pipeline.Environment;
import me.hazch.pvpclient.visual.shaderpack.pipeline.UniformValue;
import me.hazch.pvpclient.visual.shaderpack.properties.ShaderProperties;
import me.hazch.pvpclient.visual.shaderpack.source.PackText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.block.entity.BlockEntityRenderDispatcher;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.taumc.celeritas.impl.render.terrain.CeleritasWorldRenderer;

/**
 * What is not terrain in the shadow map: the entities (the player, mobs, dropped items...) and the block entities (chests, signs...)
 * that cast a shadow, drawn by the game's own renderers with the pack's {@code shadow} program on, into the map that the terrain
 * has just been drawn into. The pack can leave either out ({@code shadowEntities}, {@code shadowBlockEntities}).
 *
 * <p>Not the game's {@code renderEntities}, which would leave out everything that the camera does not see, the player in the first
 * person, and unbind the map's framebuffer for the outlines: the entities are visited here and tested against the shadow camera's
 * view. What the game would draw next to a model is left out too: no name tags, no blob of shadow under a mob.
 *
 * <p>A failure here turns off the entities only; the terrain's shadows and the pack go on.
 */
final class PackShadowEntities {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Visual");
	private static final String PROGRAM = "shadow";
	/** The entities drawn into the map in a frame at most: a server that fills the world with them gets them drawn once, not twice. */
	static final int MAX_ENTITIES = 256;
	/** Blocks added to the box of an entity for the test against the view: a model sticks out of its box. */
	private static final float MARGIN = 1.0F;
	private static final float ALPHA_REFERENCE = 0.1F;
	private static final float[] NO_ENTITY_COLOR = {0.0F, 0.0F, 0.0F, 0.0F};
	private static final int MAX_MESSAGE = 500;

	private final StageProgram program;
	/** Whether each kind is still drawn: the pack's choice at first, and a kind that fails is turned off without the other. */
	private boolean entitiesOn;
	private boolean blockEntitiesOn;

	private PackShadowEntities(StageProgram program, boolean entities, boolean blockEntities) {
		this.program = program;
		this.entitiesOn = entities;
		this.blockEntitiesOn = blockEntities;
	}

	/**
	 * The entities' part of the shadow map of a pack, or null when the pack leaves them out or its shadow program cannot be used
	 * for them (said in the log: only the terrain casts shadows then). The program is added to {@code built} as soon as it exists.
	 */
	static PackShadowEntities create(ShaderPack pack, OptionValues values, Map<String, String> macros, ShaderProperties properties,
			List<PackProgram> built) {
		boolean entities = properties.flag("shadowEntities", true);
		boolean blockEntities = properties.flag("shadowBlockEntities", true);
		if (!entities && !blockEntities) {
			LOGGER.info("Shader pack {}: its shadow map leaves out entities and block entities, as the pack asks", pack.name());
			return null;
		}
		try {
			StageProgram program = PackStagePrograms.compile(pack, PROGRAM, values, macros, properties, false);
			built.add(program.program());
			return new PackShadowEntities(program, entities, blockEntities);
		} catch (RuntimeException e) {
			LOGGER.warn("Shader pack {}: the shadow program cannot be used for entities, so only the terrain casts shadows: {}", pack.name(),
				PackText.clean(String.valueOf(e.getMessage()), MAX_MESSAGE));
			return null;
		}
	}

	/** Whether there is nothing left to draw: the pack asked for neither kind, or both failed. */
	boolean isDisabled() {
		return !entitiesOn && !blockEntitiesOn;
	}

	void delete() {
		program.delete();
	}

	/**
	 * Draws them. The map's framebuffer is bound and the shadow camera's matrices are loaded, as for the terrain.
	 *
	 * @param drawBuffers points {@code gl_FragData} at the buffers of the map
	 * @return whether the game's GL state was used (so that its copy has to be made to agree with GL afterwards, see {@link GameGlScope})
	 */
	boolean draw(PackShadow.Frame frame, CeleritasWorldRenderer renderer, PackRuntime runtime, int worldPass,
			Supplier<Map<String, UniformValue>> uniforms, Consumer<int[]> drawBuffers) {
		if (isDisabled() || frame.minecraft().world == null) {
			return false;
		}
		GpuTimers.mark("shadow: entities");
		drainGlErrors();
		try (GameGlScope scope = GameGlScope.open(PackRuntime.MAX_UNITS)) {
			prepareState();
			program.activate(runtime, worldPass, uniforms, drawBuffers);
			program.setEntityColor(NO_ENTITY_COLOR);
			drawAll(frame, renderer);
		} catch (RuntimeException | StackOverflowError | LinkageError e) {
			// Setting up went wrong: nothing of this can be drawn.
			entitiesOn = false;
			blockEntitiesOn = false;
			LOGGER.error("Entities left out of the shadow map from now on (the terrain's shadows and the pack go on): {}", e.getMessage(), e);
		}
		return true;
	}

	/** What the game draws entities with, set through the game's own calls so that its copy of the state stays true. */
	private static void prepareState() {
		GlStateManager.activeTexture(GL13.GL_TEXTURE0);
		GlStateManager.enableTexture();
		GlStateManager.enableDepthTest();
		GlStateManager.depthFunc(GL11.GL_LEQUAL);
		GlStateManager.depthMask(true);
		GlStateManager.disableBlend();
		GlStateManager.enableAlphaTest();
		GlStateManager.alphaFunc(GL11.GL_GREATER, ALPHA_REFERENCE);
		GlStateManager.colorMask(true, true, true, true);
		GlStateManager.color4f(1.0F, 1.0F, 1.0F, 1.0F);
	}

	private void drawAll(PackShadow.Frame frame, CeleritasWorldRenderer renderer) {
		Minecraft minecraft = frame.minecraft();
		minecraft.gameRenderer.enableLightMap();
		try {
			if (entitiesOn) {
				entitiesOn = drawKind("entities", () -> drawEntities(frame));
			}
			if (blockEntitiesOn) {
				blockEntitiesOn = drawKind("block entities", () -> drawBlockEntities(frame, renderer));
			}
		} finally {
			minecraft.gameRenderer.disableLightMap();
		}
	}

	/**
	 * Runs one kind's drawing. A failure (an exception, or an error GL reported meanwhile) turns that kind off for the rest of the
	 * session, said once, and the other kind goes on.
	 *
	 * @return whether the kind is still on
	 */
	private static boolean drawKind(String kind, Runnable drawing) {
		try {
			drawing.run();
			checkNoGlError(kind);
			return true;
		} catch (RuntimeException | StackOverflowError | LinkageError e) {
			drainGlErrors();
			LOGGER.error("The {} are left out of the shadow map from now on (the terrain's shadows and the rest of the pack go on): {}", kind,
				e.getMessage(), e);
			return false;
		}
	}

	private static void drawEntities(PackShadow.Frame frame) {
		Minecraft minecraft = frame.minecraft();
		ClientWorld world = minecraft.world;
		Entity camera = frame.camera();
		float tickDelta = frame.tickDelta();
		// The numbers the game's own pass takes from the camera: where positions are measured from, and what is near enough to draw.
		double x = camera.lastX + (camera.x - camera.lastX) * tickDelta;
		double y = camera.lastY + (camera.y - camera.lastY) * tickDelta;
		double z = camera.lastZ + (camera.z - camera.lastZ) * tickDelta;
		EntityRenderDispatcher dispatcher = minecraft.getEntityRenderDispatcher();
		dispatcher.prepare(world, minecraft.textRenderer, minecraft.getCamera(), minecraft.targetEntity, minecraft.options, tickDelta);
		dispatcher.setCameraPos(camera.prevX + (camera.x - camera.prevX) * tickDelta, camera.prevY + (camera.y - camera.prevY) * tickDelta,
			camera.prevZ + (camera.z - camera.prevZ) * tickDelta);
		ShadowCuller culler = culler(frame);
		boolean hadBlobShadows = dispatcher.shouldRenderShadow();
		dispatcher.setRenderShadow(false);
		try {
			int drawn = 0;
			for (Entity entity : world.getEntities()) {
				if (drawn >= MAX_ENTITIES) {
					break;
				}
				if (dispatcher.shouldRender(entity, culler, x, y, z)) {
					dispatcher.render(entity, tickDelta, true);
					drawn++;
				}
			}
		} finally {
			dispatcher.setRenderShadow(hadBlobShadows);
		}
	}

	/** Celeritas has already listed the sections that the shadow camera sees: its list of their block entities is the one to draw. */
	private static void drawBlockEntities(PackShadow.Frame frame, CeleritasWorldRenderer renderer) {
		Minecraft minecraft = frame.minecraft();
		Entity camera = frame.camera();
		float tickDelta = frame.tickDelta();
		BlockEntityRenderDispatcher.INSTANCE.prepare(minecraft.world, minecraft.getTextureManager(), minecraft.textRenderer,
			minecraft.getCamera(), tickDelta);
		BlockEntityRenderDispatcher.offsetX = camera.prevX + (camera.x - camera.prevX) * tickDelta;
		BlockEntityRenderDispatcher.offsetY = camera.prevY + (camera.y - camera.prevY) * tickDelta;
		BlockEntityRenderDispatcher.offsetZ = camera.prevZ + (camera.z - camera.prevZ) * tickDelta;
		renderer.renderBlockEntities(tickDelta);
	}

	private static ShadowCuller culler(PackShadow.Frame frame) {
		Environment environment = frame.environment();
		return new ShadowCuller(frame.view().viewProjection(), environment.cameraX(), environment.cameraY(), environment.cameraZ(), MARGIN);
	}

	private static void drainGlErrors() {
		for (int i = 0; i < 16 && GL11.glGetError() != GL11.GL_NO_ERROR; i++) {
			// Not ours.
		}
	}

	private static void checkNoGlError(String kind) {
		int error = GL11.glGetError();
		if (error != GL11.GL_NO_ERROR) {
			drainGlErrors();
			throw new IllegalStateException("OpenGL reported error 0x" + Integer.toHexString(error) + " while the " + kind
				+ " were drawn into the shadow map");
		}
	}
}
