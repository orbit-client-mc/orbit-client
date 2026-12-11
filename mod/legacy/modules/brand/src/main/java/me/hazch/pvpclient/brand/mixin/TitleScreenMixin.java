package me.hazch.pvpclient.brand.mixin;

import me.hazch.pvpclient.brand.TitleBadge;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.menu.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The Orbit client badge under the Minecraft logo. */
@Mixin(TitleScreen.class)
abstract class TitleScreenMixin extends Screen {

	/** The first row of buttons, as the title screen lays them out in init. */
	private static final int BUTTONS_BELOW_QUARTER = 48;

	@Inject(method = "render", at = @At("TAIL"))
	private void pvpclient$drawBadge(int mouseX, int mouseY, float tickDelta, CallbackInfo ci) {
		TitleBadge.draw(width, height / 4 + BUTTONS_BELOW_QUARTER);
	}
}
