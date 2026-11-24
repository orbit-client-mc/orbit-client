package me.hazch.pvpclient.performance.render;

import net.minecraft.client.entity.particle.Particle;
import net.minecraft.client.render.Culler;
import net.minecraft.client.render.FrustumCuller;

/**
 * Skips building vertices for particles outside the camera frustum. Uses the frustum the game renderer
 * already computed for terrain this frame, so there is no extra GL query and no allocation per particle.
 */
public final class ParticleCulling {

	/** Particles are billboards up to ~0.6 blocks wide and move during the frame; stay generous. */
	private static final double MARGIN = 1.0;

	private static FrustumCuller culler;

	private ParticleCulling() {
	}

	public static void begin(Culler frameCuller) {
		culler = frameCuller instanceof FrustumCuller frustum ? frustum : null;
	}

	public static void end() {
		culler = null;
	}

	public static boolean isVisible(Particle particle) {
		FrustumCuller current = culler;
		if (current == null) {
			return true;
		}
		return current.isVisible(
			Math.min(particle.prevX, particle.x) - MARGIN,
			Math.min(particle.prevY, particle.y) - MARGIN,
			Math.min(particle.prevZ, particle.z) - MARGIN,
			Math.max(particle.prevX, particle.x) + MARGIN,
			Math.max(particle.prevY, particle.y) + MARGIN,
			Math.max(particle.prevZ, particle.z) + MARGIN
		);
	}
}
