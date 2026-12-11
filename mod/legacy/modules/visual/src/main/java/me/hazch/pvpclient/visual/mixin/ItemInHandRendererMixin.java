package me.hazch.pvpclient.visual.mixin;

import me.hazch.pvpclient.visual.animation.OldAnimations;
import me.hazch.pvpclient.visual.animation.UseActions;
import me.hazch.pvpclient.visual.view.Distractions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.client.render.ItemInHandRenderer;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.7 first-person animations: while an item is used, vanilla passes a swing progress of 0 to the item
 * transform; 1.7 passed the real one, so block-hitting, eating and drawing a bow kept swinging.
 */
@Mixin(ItemInHandRenderer.class)
abstract class ItemInHandRendererMixin {

	@Shadow
	@Final
	private Minecraft minecraft;

	@Shadow
	private ItemStack itemInHand;

	@Unique
	private float pvpclient$tickDelta;

	@Inject(method = "renderInFirstPerson", at = @At("HEAD"))
	private void pvpclient$rememberTickDelta(float tickDelta, CallbackInfo ci) {
		pvpclient$tickDelta = tickDelta;
	}

	@ModifyArg(
		method = "renderInFirstPerson",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/ItemInHandRenderer;applyFirstPersonTransform(FF)V"),
		index = 1
	)
	private float pvpclient$swingWhileUsing(float swingProgress) {
		LocalClientPlayerEntity player = minecraft.player;
		if (player == null || itemInHand == null || player.getItemUseTimer() <= 0) {
			return swingProgress;
		}
		return OldAnimations.swingsWhileUsing(UseActions.of(itemInHand.getUseAction()))
			? player.getAttackAnimationProgress(pvpclient$tickDelta)
			: swingProgress;
	}

	@Inject(method = "renderInWaterEffect", at = @At("HEAD"), cancellable = true)
	private void pvpclient$noWaterOverlay(float tickDelta, CallbackInfo ci) {
		if (Distractions.hideWaterOverlay()) {
			ci.cancel();
		}
	}

	@Inject(method = "renderOnFireEffect", at = @At("HEAD"), cancellable = true)
	private void pvpclient$noFireOverlay(float tickDelta, CallbackInfo ci) {
		if (!Distractions.showFire()) {
			ci.cancel();
		}
	}

	/** The fire overlay's vertical offset; a lower level sinks it down the screen. */
	@ModifyArg(
		method = "renderOnFireEffect",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/platform/GlStateManager;translatef(FFF)V"),
		index = 1
	)
	private float pvpclient$lowerFire(float y) {
		return Distractions.fireOffset(y);
	}
}
