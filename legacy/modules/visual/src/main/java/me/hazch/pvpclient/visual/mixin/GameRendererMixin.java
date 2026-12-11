package me.hazch.pvpclient.visual.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.hazch.pvpclient.visual.freelook.Freelook;
import me.hazch.pvpclient.visual.post.PostEffects;
import me.hazch.pvpclient.visual.texture.Anisotropy;
import me.hazch.pvpclient.visual.zoom.Zoom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Zoom (FOV and mouse speed), freelook's mouse, anisotropic filtering and the screen effects, once per frame. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {

	@Shadow
	private Minecraft minecraft;

	/** Whether vanilla clears the depth buffer for the hand this frame. */
	@Shadow
	private boolean newCamPitch;

	/**
	 * The world is fully drawn and the hand not yet: the last moment the world's depth exists. This is the private
	 * world pass, {@code render(IFJ)V}; the public {@code render(FJ)V} has no "hand" step.
	 */
	@Inject(
		method = "render(IFJ)V",
		at = @At(value = "INVOKE_STRING", target = "Lnet/minecraft/util/profiler/Profiler;swap(Ljava/lang/String;)V", args = "ldc=hand")
	)
	private void pvpclient$captureDepth(int anaglyphPass, float tickDelta, long renderTimeLimit, CallbackInfo ci) {
		PostEffects.captureWorldDepth(minecraft, newCamPitch);
	}

	@Inject(method = "render(FJ)V", at = @At("HEAD"))
	private void pvpclient$beginFrame(float tickDelta, long startTime, CallbackInfo ci) {
		Zoom.frame(minecraft);
		Freelook.frame(minecraft);
		Anisotropy.update(minecraft);
	}

	/** Right after the world (and any vanilla shader) is drawn, before the HUD and screens. */
	@Inject(
		method = "render(FJ)V",
		at = @At(value = "INVOKE_STRING", target = "Lnet/minecraft/util/profiler/Profiler;swap(Ljava/lang/String;)V", args = "ldc=gui")
	)
	private void pvpclient$screenEffects(float tickDelta, long startTime, CallbackInfo ci) {
		PostEffects.apply(minecraft);
	}

	/** The world's FOV only; the hand keeps its own (vanilla calls this with {@code false} for it). */
	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void pvpclient$zoom(float tickDelta, boolean fovChanged, CallbackInfoReturnable<Float> cir) {
		if (fovChanged) {
			cir.setReturnValue(cir.getReturnValueF() * Zoom.fovMultiplier());
		}
	}

	/** The mouse, slower while zoomed; in freelook it turns the camera and the player is left as it is. */
	@WrapOperation(
		method = "render(FJ)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/entity/living/player/LocalClientPlayerEntity;updateLocalPlayerCamera(FF)V"
		)
	)
	private void pvpclient$mouseTurn(LocalClientPlayerEntity player, float yaw, float pitch, Operation<Void> original) {
		float scale = Zoom.sensitivityMultiplier();
		if (!Freelook.turn(yaw * scale, pitch * scale)) {
			original.call(player, yaw * scale, pitch * scale);
		}
	}
}
