package me.hazch.pvpclient.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import me.hazch.pvpclient.visual.zoom.Zoom;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Narrows the world's field of view while zoomed. The hand keeps its own field of view, as in vanilla. */
@Mixin(Camera.class)
abstract class ZoomCameraMixin {
	@ModifyReturnValue(method = "calculateFov", at = @At("RETURN"))
	private float pvpclient$zoomIn(float fov) {
		return fov * Zoom.fovMultiplier();
	}
}
