package me.hazch.pvpclient.visual.post;

import me.hazch.pvpclient.visual.freelook.Freelook;
import me.hazch.pvpclient.visual.shaderpack.pipeline.Environment;
import me.hazch.pvpclient.visual.shaderpack.pipeline.MatrixMath;
import me.hazch.pvpclient.visual.shaderpack.pipeline.PackConstants;
import me.hazch.pvpclient.visual.shaderpack.pipeline.Smoothed;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.options.GameOptions;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.living.LivingEntity;
import net.minecraft.entity.living.effect.StatusEffect;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.LightType;
import net.minecraft.world.biome.Biome;

/**
 * Reads the game each frame for what the pack's uniforms about the camera, the light and the weather are made from, and keeps
 * what has to be remembered from one frame to the next: where the camera was, and the values that follow their target slowly.
 * Render thread only.
 */
final class PackEnvironment {

	private static final float HALF_TURN_DEGREES = 180.0F;
	private static final int FLUID_WATER = 1;
	private static final int FLUID_LAVA = 2;

	private double[] previousCamera;
	private Smoothed smoothed;

	/** Forgets the camera and what was smoothed from frame to frame: a different pack starts from what is there. */
	void forget() {
		previousCamera = null;
		smoothed = null;
	}

	/**
	 * The environment of the frame being drawn. With no world (the menu) it is the neutral one, and the memory is forgotten so that
	 * the first frame in a world starts from what is there instead of smoothing from a menu.
	 *
	 * @param centerDepth the depth at the centre of the screen as last measured ({@link PackRuntime#centerDepth()})
	 */
	Environment capture(Minecraft minecraft, float tickDelta, PackConstants constants, float frameSeconds, float centerDepth) {
		ClientWorld world = minecraft.world;
		Entity camera = minecraft.getCamera();
		if (world == null || camera == null) {
			previousCamera = null;
			smoothed = null;
			return Environment.NEUTRAL;
		}

		double x = camera.lastX + (camera.x - camera.lastX) * tickDelta;
		// cameraPosition is where the eyes are: the camera matrices (and so what a pack rebuilds world positions from) include the eye height.
		double y = camera.lastY + (camera.y - camera.lastY) * tickDelta + camera.getEyeHeight();
		double z = camera.lastZ + (camera.z - camera.lastZ) * tickDelta;
		double[] before = previousCamera == null ? new double[] {x, y, z} : previousCamera;
		previousCamera = new double[] {x, y, z};

		BlockPos eyes = new BlockPos(x, y, z);
		int blockLight = world.getBrightness(LightType.BLOCK, eyes);
		int skyLight = world.getBrightness(LightType.SKY, eyes);
		float rain = world.getRain(tickDelta);
		smoothed = smoothed == null
			? Smoothed.start(blockLight, skyLight, centerDepth)
			: smoothed.advance(blockLight, skyLight, rain, centerDepth, constants, frameSeconds);

		Biome biome = world.getBiome(eyes);
		return new Environment(
			x, y, z, before[0], before[1], before[2],
			world.getTimeOfDay(tickDelta), world.getMoonPhase(),
			blockLight, skyLight, smoothed.eyeBlockLight(), smoothed.eyeSkyLight(),
			fluidAtEyes(camera),
			rain, world.getThunder(tickDelta), smoothed.wetness(),
			effect(camera, StatusEffect.NIGHTVISION), effect(camera, StatusEffect.BLINDNESS), brightnessOption(minecraft.options),
			smoothed.centerDepth(),
			biome.temperature, biome.downfall, biome.id,
			color(world.getFogColor(tickDelta)), color(world.getSkyColor(camera, tickDelta)));
	}

	/**
	 * The turn of the player's view the way the game makes it for the first person camera (pitch, then yaw), without the
	 * bobbing: the frame's own camera matrix is not there yet when the pack's uniforms are worked out, and the sun and the moon in
	 * view space only need the rotation. The identity with no world.
	 */
	float[] viewRotation(Minecraft minecraft, float tickDelta) {
		Entity camera = minecraft.getCamera();
		if (minecraft.world == null || camera == null) {
			return MatrixMath.identity();
		}
		float yaw = Freelook.yaw(camera.lastYaw + (camera.yaw - camera.lastYaw) * tickDelta);
		float pitch = Freelook.pitch(camera.lastPitch + (camera.pitch - camera.lastPitch) * tickDelta);
		return MatrixMath.multiply(MatrixMath.rotationX(pitch), MatrixMath.rotationY(yaw + HALF_TURN_DEGREES));
	}

	private static int fluidAtEyes(Entity camera) {
		if (camera.isSubmergedIn(Material.WATER)) {
			return FLUID_WATER;
		}
		return camera.isSubmergedIn(Material.LAVA) ? FLUID_LAVA : 0;
	}

	/** 1 while the effect is on, 0 otherwise: the game fades some of them out, which a pack does not need to know. */
	private static float effect(Entity entity, StatusEffect effect) {
		return entity instanceof LivingEntity living && living.hasStatusEffect(effect) ? 1.0F : 0.0F;
	}

	private static float brightnessOption(GameOptions options) {
		return options == null ? 0.0F : options.gamma;
	}

	private static float[] color(Vec3d color) {
		return new float[] {(float) color.x, (float) color.y, (float) color.z};
	}
}
