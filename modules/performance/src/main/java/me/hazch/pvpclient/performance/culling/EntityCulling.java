package me.hazch.pvpclient.performance.culling;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.performance.PerformanceOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.entity.Entity;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.util.math.Box;

/**
 * Skips drawing entities hidden behind opaque blocks. A hidden entity is re-tested every frame in which it or the
 * eye moved, so it shows up the moment it comes around a corner; while neither moved the answer cannot change
 * except by a block changing, so it is kept for a short while (a wall broken in front of a still entity shows it
 * that much later). A visible one is re-tested after a short delay, which at worst draws something that just went
 * behind a wall for a few frames longer. Render thread only.
 */
public final class EntityCulling {

	private static final long VISIBLE_RECHECK_NANOS = 50_000_000L;
	private static final long STILL_HIDDEN_RECHECK_NANOS = 100_000_000L;
	private static final WorldOpacity OPACITY = new WorldOpacity();

	private EntityCulling() {
	}

	/** True when the entity is hidden; only its name tag should then be drawn, as vanilla shows it through walls. */
	public static boolean isHidden(Entity entity, EntityRenderDispatcher dispatcher) {
		if (!ClientConfig.get(PerformanceOptions.ENTITY_CULLING) || isExempt(entity, dispatcher)) {
			return false;
		}
		CullingState state = (CullingState) entity;
		long now = System.nanoTime();
		boolean known = state.pvpclient$hasCullResult();
		boolean culled = state.pvpclient$isCulled();
		long age = now - state.pvpclient$cullCheckedAt();
		if (known && !culled && age < VISIBLE_RECHECK_NANOS) {
			return false;
		}
		Box box = entity.getShape();
		if (box == null || box.isInvalid() || box.getAverageSideLength() == 0.0) {
			return false;
		}
		// Cover both the last and the current tick position: the drawn position is interpolated in between.
		double moveX = entity.prevX - entity.x;
		double moveY = entity.prevY - entity.y;
		double moveZ = entity.prevZ - entity.z;
		double eyeX = dispatcher.cameraX;
		double eyeY = dispatcher.cameraY + dispatcher.camera.getEyeHeight();
		double eyeZ = dispatcher.cameraZ;
		double minX = box.minX + Math.min(0, moveX);
		double minY = box.minY + Math.min(0, moveY);
		double minZ = box.minZ + Math.min(0, moveZ);
		double maxX = box.maxX + Math.max(0, moveX);
		double maxY = box.maxY + Math.max(0, moveY);
		double maxZ = box.maxZ + Math.max(0, moveZ);
		CullQuery query = state.pvpclient$cullQuery();
		if (known && culled && age < STILL_HIDDEN_RECHECK_NANOS
			&& query.matches(eyeX, eyeY, eyeZ, minX, minY, minZ, maxX, maxY, maxZ)) {
			return true;
		}
		Minecraft minecraft = Minecraft.getInstance();
		minecraft.profiler.push("pvpclient_culling");
		try {
			OPACITY.reset(dispatcher.world);
			boolean hidden = !OcclusionCuller.isVisible(OPACITY, eyeX, eyeY, eyeZ, minX, minY, minZ, maxX, maxY, maxZ);
			state.pvpclient$setCullResult(hidden, now);
			query.set(eyeX, eyeY, eyeZ, minX, minY, minZ, maxX, maxY, maxZ);
			return hidden;
		} finally {
			minecraft.profiler.pop();
		}
	}

	private static boolean isExempt(Entity entity, EntityRenderDispatcher dispatcher) {
		Entity camera = dispatcher.camera;
		return camera == null
			|| dispatcher.world == null
			|| Minecraft.getInstance().options.perspective != 0
			|| entity == camera
			|| entity.rider == camera
			|| camera.rider == entity
			|| entity.ignoreCameraFrustum
			|| entity.ticks == 0
			|| drawsOnlyItsLabel(entity);
	}

	/**
	 * Invisible non-players with nothing equipped (server holograms, mostly) draw no model, only a name tag that
	 * shows through walls anyway: testing them costs rays and saves nothing. Invisible players are left alone,
	 * since spectators and teammates may still see them.
	 */
	private static boolean drawsOnlyItsLabel(Entity entity) {
		if (!entity.isInvisible() || entity instanceof PlayerEntity) {
			return false;
		}
		return !Holograms.isEquipped(entity);
	}
}
