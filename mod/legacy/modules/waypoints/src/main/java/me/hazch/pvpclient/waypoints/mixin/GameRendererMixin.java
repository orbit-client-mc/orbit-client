package me.hazch.pvpclient.waypoints.mixin;

import me.hazch.pvpclient.waypoints.render.WaypointRenderer;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {

	/** The whole world is drawn and the camera is still in place; the hand comes next, over the labels. */
	@Inject(method = "render(IFJ)V", at = @At(value = "INVOKE_STRING",
		target = "Lnet/minecraft/util/profiler/Profiler;swap(Ljava/lang/String;)V", args = "ldc=hand"))
	private void pvpclient$drawWaypoints(CallbackInfo ci) {
		WaypointRenderer.render();
	}
}
