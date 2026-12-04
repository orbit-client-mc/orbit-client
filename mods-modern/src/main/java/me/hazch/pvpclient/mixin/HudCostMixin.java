package me.hazch.pvpclient.mixin;

import me.hazch.pvpclient.probe.CostProbes;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets the meter leave the in-game HUD out for a moment, to learn what it costs. */
@Mixin(Gui.class)
abstract class HudCostMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void pvpclient$skipForTheMeter(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo info) {
		if (CostProbes.HUD.shouldSkip()) {
			info.cancel();
		}
	}
}
