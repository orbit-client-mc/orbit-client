package me.hazch.pvpclient.visual.post;

import java.io.IOException;
import me.hazch.pvpclient.visual.shaderpack.gbuffers.GeometryStage;
import me.hazch.pvpclient.visual.shaderpack.settings.PackSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.Culler;
import net.minecraft.client.render.world.WorldRenderer;
import net.minecraft.entity.Entity;
import org.embeddedt.embeddium.impl.gl.shader.GlProgram;
import org.embeddedt.embeddium.impl.render.chunk.shader.ChunkShaderInterface;
import org.embeddedt.embeddium.impl.render.chunk.shader.ChunkShaderOptions;

/** What the shader-pack mixins call; the rest of the pack's machinery stays private to this package. */
public final class PackBridge {

	private PackBridge() {
	}

	/** The pack's program for a Celeritas terrain pass, or null to let Celeritas use its own. Never throws. */
	public static GlProgram<ChunkShaderInterface> terrainProgram(ChunkShaderOptions options) {
		return PackHost.terrainProgram(options);
	}

	/**
	 * The world of a frame is about to be drawn; {@code tickDelta} is how far the frame is into the current game tick.
	 * {@code newFrame} is false for the second drawing of a frame (anaglyph 3D), which has the same time and weather as the first.
	 */
	public static void beginWorld(Minecraft minecraft, float tickDelta, boolean newFrame) {
		PackHost.beginWorld(minecraft, tickDelta, newFrame);
	}

	/**
	 * The camera of the world pass is set up: remembers its matrices (read from the GL matrix stack) for the uniforms of the
	 * pack's programs for everything the game draws itself. Call once per world pass, right after the camera is set.
	 */
	public static void captureCamera() {
		PackHost.captureCamera();
	}

	/**
	 * The opaque geometry is drawn and the translucent terrain (water, glass) is about to be: keeps the depth drawn so far for the
	 * pack's {@code depthtex1} and runs its {@code deferred} passes. Does nothing unless the pack has the world. Never throws.
	 */
	public static void beginTranslucents() {
		PackHost.beginTranslucents();
	}

	/**
	 * What the game is about to draw is {@code stage}: draws it with the pack's program for it (or the one that stands in) until
	 * {@link #exitStage}. Stages nest; does nothing unless the pack has the world. Never throws.
	 */
	public static void enterStage(GeometryStage stage) {
		PackHost.enterStage(stage);
	}

	/**
	 * What {@link #enterStage} began is drawn. Also ends every stage entered after {@code stage} that was not left, and goes
	 * back to the program of the one before. Ignored when {@code stage} is not active. Never throws.
	 */
	public static void exitStage(GeometryStage stage) {
		PackHost.exitStage(stage);
	}

	/**
	 * The game turned the texture of the active unit on ({@code true}) or off. While a stage's program is on, drawing without a
	 * texture reads a white texel instead of the texture left bound. Cheap when no stage is active. Never throws.
	 */
	public static void textureToggled(boolean enabled) {
		PackHost.textureToggled(enabled);
	}

	/**
	 * The game is drawing a mob tinted (red when hurt; the tint is {@code red}, {@code green}, {@code blue} and its strength
	 * {@code alpha}), or with all zeros no longer. Gives the pack's programs its {@code entityColor}. Never throws.
	 */
	public static void setEntityColor(float red, float green, float blue, float alpha) {
		PackHost.setEntityColor(red, green, blue, alpha);
	}

	/** Whether the game's changes to the blending are being ignored, because the program that draws asks for its own. */
	public static boolean isBlendLocked() {
		return PackHost.isBlendLocked();
	}

	/** Whether the game's changes to the alpha test are being ignored, because the program that draws asks for its own. */
	public static boolean isAlphaTestLocked() {
		return PackHost.isAlphaTestLocked();
	}

	/**
	 * The terrain of the camera is about to be set up: draws the pack's shadow map first, if it has one. Does nothing unless the pack
	 * has the world. Never throws; a shadow map that fails is turned off on its own.
	 */
	public static void shadowPass(WorldRenderer world, Entity camera, double tickDelta, Culler culler, boolean spectator) {
		PackHost.shadowPass(world, camera, (float) tickDelta, culler, spectator);
	}

	/** The packs in the {@code shaderpacks} folder, by name. */
	public static java.util.List<String> availablePacks(Minecraft minecraft) {
		return PackChoice.available(minecraft);
	}

	/** The pack chosen, or null for none; it may be one that failed ({@link #packProblem()}). */
	public static String chosenPack(Minecraft minecraft) {
		PackChoice.ensureStartup(minecraft);
		return PackChoice.chosen();
	}

	/** Whether {@code -Dpvpclient.shaderpack} is on the command line: it decides the pack at start-up, over what the screen saved. */
	public static boolean javaOptionPresent() {
		return PackChoice.javaOptionPresent();
	}

	/** Why the chosen pack is not being drawn, worded for the screen, or null. */
	public static String packProblem() {
		return PackChoice.problem();
	}

	/** Whether the chosen pack was read and is being drawn. */
	public static boolean packRunning() {
		return PackHost.running();
	}

	/**
	 * Changes the pack now (null for none), also to read the same one again. Client thread, from a screen: it reads the pack and
	 * meshes the terrain again, which can take a few seconds. Never throws; a pack that cannot be read is turned off with a problem.
	 */
	public static void selectPack(Minecraft minecraft, String name) {
		PackHost.select(minecraft, name);
	}

	/**
	 * What can be set in the pack called {@code name} (a name from {@link #availablePacks}) and what is saved for it. Reads the pack
	 * and closes it again, whether or not it is the one in use.
	 *
	 * @throws IOException if there is no such pack or it cannot be read; a folder that is not a pack throws a {@link RuntimeException}
	 */
	public static PackSettings openSettings(Minecraft minecraft, String name) throws IOException {
		return PackSettingsFiles.open(minecraft, name);
	}

	/**
	 * Saves the values next to the pack. If it is the pack in use it is read again with them and the terrain meshed again, which
	 * stops the game for a few seconds. Returns whether it was.
	 */
	public static boolean saveSettings(Minecraft minecraft, PackSettings settings) throws IOException {
		return PackSettingsFiles.save(minecraft, settings);
	}

	/** Whether the shadow map is being set up and drawn: the section lists and the draw state of Celeritas are the shadow camera's. */
	public static boolean isShadowPass() {
		return PackShadow.isActive();
	}

	/** What stands for the shadow camera where Celeritas keeps what it worked out for the camera of a region. */
	public static Object shadowView() {
		return PackShadow.view();
	}

	/** Whether the pack has the world's framebuffer: the game's own off-screen passes (entity outlines) must leave it alone. */
	public static boolean holdsWorld() {
		return PackHost.holdsWorld();
	}
}
