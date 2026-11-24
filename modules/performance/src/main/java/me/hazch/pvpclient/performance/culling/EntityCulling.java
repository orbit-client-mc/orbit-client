package me.hazch.pvpclient.performance.culling;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.performance.PerformanceOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.entity.Entity;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Box;

/**
 * Skips drawing entities hidden behind opaque blocks. A hidden entity is re-tested every frame so it shows up
 * the moment it comes around a corner; a visible one is re-tested after a short delay, which at worst draws
 * something that just went behind a wall for a few frames longer. Render thread only.
 */
public final class EntityCulling {

	private static final long VISIBLE_RECHECK_NANOS = 50_000_000L;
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
		if (state.pvpclient$hasCullResult() && !state.pvpclient$isCulled()
			&& now - state.pvpclient$cullCheckedAt() < VISIBLE_RECHECK_NANOS) {
			return false;
		}
		Minecraft minecraft = Minecraft.getInstance();
		minecraft.profiler.push("pvpclient_culling");
		try {
			boolean hidden = !isVisible(entity, dispatcher);
			state.pvpclient$setCullResult(hidden, now);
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
		ItemStack[] equipment = entity.getEquipment();
		if (equipment != null) {
			for (ItemStack stack : equipment) {
				if (stack != null) {
					return false;
				}
			}
		}
		return true;
	}

	private static boolean isVisible(Entity entity, EntityRenderDispatcher dispatcher) {
		Box box = entity.getShape();
		if (box == null || box.isInvalid() || box.getAverageSideLength() == 0.0) {
			return true;
		}
		// Cover both the last and the current tick position: the drawn position is interpolated in between.
		double moveX = entity.prevX - entity.x;
		double moveY = entity.prevY - entity.y;
		double moveZ = entity.prevZ - entity.z;
		OPACITY.reset(dispatcher.world);
		return OcclusionCuller.isVisible(OPACITY,
			dispatcher.cameraX, dispatcher.cameraY + dispatcher.camera.getEyeHeight(), dispatcher.cameraZ,
			box.minX + Math.min(0, moveX), box.minY + Math.min(0, moveY), box.minZ + Math.min(0, moveZ),
			box.maxX + Math.max(0, moveX), box.maxY + Math.max(0, moveY), box.maxZ + Math.max(0, moveZ));
	}
}
