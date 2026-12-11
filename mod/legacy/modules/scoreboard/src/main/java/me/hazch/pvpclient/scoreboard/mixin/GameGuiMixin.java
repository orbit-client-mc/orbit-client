package me.hazch.pvpclient.scoreboard.mixin;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.scoreboard.ScoreboardElement;
import me.hazch.pvpclient.scoreboard.ScoreboardOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GameGui;
import net.minecraft.client.render.Window;
import net.minecraft.scoreboard.ScoreboardObjective;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Skips vanilla's sidebar when it is hidden or when ours replaces it. With F3 open the HUD elements are not
 * drawn, so vanilla's stays then.
 */
@Mixin(GameGui.class)
abstract class GameGuiMixin {

	@Shadow
	@Final
	private Minecraft minecraft;

	@Inject(method = "renderScoreboardObjective", at = @At("HEAD"), cancellable = true)
	private void pvpclient$replaceSidebar(ScoreboardObjective objective, Window window, CallbackInfo ci) {
		if (ClientConfig.get(ScoreboardOptions.HIDDEN)
			|| !minecraft.options.debugEnabled && ScoreboardElement.replacesVanilla()) {
			ci.cancel();
		}
	}
}
