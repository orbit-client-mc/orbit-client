package me.hazch.pvpclient.hud.mixin;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.hud.HudOptions;
import me.hazch.pvpclient.hud.fps.FpsLabel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GameGui;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the FPS counter after the vanilla HUD, so it sits on top of it. */
@Mixin(GameGui.class)
abstract class GameGuiMixin {

	@Unique
	private static final int PVPCLIENT$MARGIN = 4;

	@Unique
	private static final int PVPCLIENT$WHITE = 0xFFFFFF;

	@Shadow
	@Final
	private Minecraft minecraft;

	@Unique
	private final FpsLabel pvpclient$fps = new FpsLabel();

	@Inject(method = "render(F)V", at = @At("TAIL"))
	private void pvpclient$renderFps(float tickDelta, CallbackInfo ci) {
		if (!ClientConfig.get(HudOptions.FPS_COUNTER) || minecraft.options.debugEnabled) {
			return;
		}
		minecraft.textRenderer.drawWithShadow(pvpclient$fps.text(Minecraft.getCurrentFps()), PVPCLIENT$MARGIN,
			PVPCLIENT$MARGIN, PVPCLIENT$WHITE);
	}
}
