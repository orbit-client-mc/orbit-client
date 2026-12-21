package me.hazch.pvpclient.mixin;

import me.hazch.pvpclient.cosmetics.CapeFeature;
import me.hazch.pvpclient.cosmetics.CosmeticsTexts;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A wide button at the end of the game's skin options, under the "Cape" switch, that opens the cape editor. */
@Mixin(SkinCustomizationScreen.class)
abstract class SkinCustomizationScreenMixin extends OptionsSubScreen {

	private SkinCustomizationScreenMixin(Screen lastScreen, Options options, Component title) {
		super(lastScreen, options, title);
	}

	@Inject(method = "addOptions", at = @At("TAIL"))
	private void pvpclient$addCapeButton(CallbackInfo info) {
		if (list != null) {
			list.addBig(Button.builder(Component.literal(CosmeticsTexts.EDIT_CAPE_BUTTON.get()),
				button -> CapeFeature.openEditor(this)).build());
		}
	}
}
