package me.hazch.pvpclient.visual.mixin.shadow;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.visual.post.PackBridge;
import net.minecraft.client.render.Culler;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.world.WorldRenderer;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The shadow map is drawn right before the game sets up the terrain of the camera: Celeritas wants to be told about the shadow
 * camera first, so that the one search for the visible sections can serve both.
 */
@Mixin(GameRenderer.class)
abstract class GameRendererShadowMixin {

	@WrapOperation(
		method = "render(IFJ)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/render/world/WorldRenderer;setupRender("
				+ "Lnet/minecraft/entity/Entity;DLnet/minecraft/client/render/Culler;IZ)V"
		)
	)
	private void pvpclient$shadowMapFirst(WorldRenderer worldRenderer, Entity camera, double tickDelta, Culler culler, int frameId,
			boolean spectator, Operation<Void> original) {
		PackBridge.shadowPass(worldRenderer, camera, tickDelta, culler, spectator);
		original.call(worldRenderer, camera, tickDelta, culler, frameId, spectator);
	}
}
