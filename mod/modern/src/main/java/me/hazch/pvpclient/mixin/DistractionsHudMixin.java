package me.hazch.pvpclient.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import me.hazch.pvpclient.visual.view.Distractions;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The overlays over the whole screen that "fewer distractions" can take away: a worn pumpkin and the portal. */
@Mixin(Hud.class)
abstract class DistractionsHudMixin {
	/** The only {@code Optional.isPresent} there asks whether the worn item covers the view (a carved pumpkin). */
	@ModifyExpressionValue(method = "extractCameraOverlays",
		at = @At(value = "INVOKE", target = "Ljava/util/Optional;isPresent()Z"))
	private boolean pvpclient$hideThePumpkin(boolean coversTheView) {
		return coversTheView && !Distractions.hidePumpkin();
	}

	@Inject(method = "extractPortalOverlay", at = @At("HEAD"), cancellable = true)
	private void pvpclient$hideThePortal(GuiGraphicsExtractor graphics, float alpha, CallbackInfo info) {
		if (Distractions.hidePortalOverlay()) {
			info.cancel();
		}
	}
}
