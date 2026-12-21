package me.hazch.pvpclient.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.visual.freelook.Freelook;
import me.hazch.pvpclient.visual.zoom.Zoom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.joml.Vector2i;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The mouse while zoomed or in freelook: zoom and freelook are updated once per frame before the mouse turns the
 * player, the zoom slows the turn and takes the wheel, and freelook turns its camera instead of the player.
 */
@Mixin(MouseHandler.class)
abstract class MouseLookMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	@Inject(method = "handleAccumulatedMovement", at = @At("HEAD"))
	private void pvpclient$updateZoomAndFreelook(CallbackInfo info) {
		Zoom.frame(minecraft);
		Freelook.frame(minecraft);
	}

	@WrapOperation(method = "turnPlayer",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
	private void pvpclient$turnWithZoomAndFreelook(LocalPlayer player, double yaw, double pitch,
			Operation<Void> original) {
		double scale = Zoom.sensitivityMultiplier();
		if (!Freelook.turn(yaw * scale, pitch * scale)) {
			original.call(player, yaw * scale, pitch * scale);
		}
	}

	/** A wheel movement the zoom takes reaches the rest of the game as no movement at all. */
	@ModifyExpressionValue(method = "onScroll", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/ScrollWheelHandler;onMouseScroll(DD)Lorg/joml/Vector2i;"))
	private Vector2i pvpclient$zoomWithTheWheel(Vector2i wheel) {
		int notches = wheel.y == 0 ? -wheel.x : wheel.y;
		return Zoom.scroll(notches) ? new Vector2i() : wheel;
	}
}
