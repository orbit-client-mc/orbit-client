package me.hazch.pvpclient.visual.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import me.hazch.pvpclient.visual.crosshair.Crosshair;
import me.hazch.pvpclient.visual.view.Distractions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GameGui;
import net.minecraft.client.render.Window;
import net.minecraft.client.render.platform.GlStateManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The custom crosshair, and the full-screen overlays that can be hidden. */
@Mixin(GameGui.class)
abstract class GameGuiMixin {

	@Shadow
	@Final
	private Minecraft minecraft;

	/** Vanilla asks {@code hasCrosshair()} right before drawing its texture; when ours is on we draw instead. */
	@WrapOperation(method = "render(F)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GameGui;hasCrosshair()Z"))
	private boolean pvpclient$customCrosshair(GameGui gui, Operation<Boolean> original, @Local Window window) {
		boolean visible = original.call(gui);
		if (visible && Crosshair.enabled()) {
			Crosshair.draw(minecraft, window.getWidth(), window.getHeight());
			return false;
		}
		return visible;
	}

	@Inject(method = "renderVignette", at = @At("HEAD"), cancellable = true)
	private void pvpclient$noVignette(float brightness, Window window, CallbackInfo ci) {
		if (Distractions.hideVignette()) {
			// What vanilla leaves the blend function as once the vignette is drawn.
			GlStateManager.blendFuncSeparate(770, 771, 1, 0);
			ci.cancel();
		}
	}

	@Inject(method = "renderPumpkinOverlay", at = @At("HEAD"), cancellable = true)
	private void pvpclient$noPumpkin(Window window, CallbackInfo ci) {
		if (Distractions.hidePumpkin()) {
			ci.cancel();
		}
	}

	@Inject(method = "renderNauseaOverlay", at = @At("HEAD"), cancellable = true)
	private void pvpclient$noPortal(float portalTime, Window window, CallbackInfo ci) {
		if (Distractions.hidePortalOverlay()) {
			ci.cancel();
		}
	}
}
