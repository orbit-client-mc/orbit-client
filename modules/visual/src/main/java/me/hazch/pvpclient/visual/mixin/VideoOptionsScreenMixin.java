package me.hazch.pvpclient.visual.mixin;

import me.hazch.pvpclient.visual.VisualTexts;
import me.hazch.pvpclient.visual.post.ShaderPacksScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.menu.options.VideoOptionsScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** "Shader packs..." in the top right corner of Video Settings, where the title leaves room. */
@Mixin(VideoOptionsScreen.class)
abstract class VideoOptionsScreenMixin extends Screen {

	@Unique
	private static final int PVPCLIENT$SHADER_PACKS_BUTTON = 0x5350;
	@Unique
	private static final int PVPCLIENT$BUTTON_WIDTH = 100;
	@Unique
	private static final int PVPCLIENT$MARGIN = 4;
	@Unique
	private static final int PVPCLIENT$TOP = 6;
	@Unique
	private static final int PVPCLIENT$BUTTON_HEIGHT = 20;

	@Inject(method = "init", at = @At("TAIL"))
	private void pvpclient$addShaderPacksButton(CallbackInfo ci) {
		buttons.add(new ButtonWidget(PVPCLIENT$SHADER_PACKS_BUTTON, width - PVPCLIENT$BUTTON_WIDTH - PVPCLIENT$MARGIN, PVPCLIENT$TOP,
			PVPCLIENT$BUTTON_WIDTH, PVPCLIENT$BUTTON_HEIGHT, VisualTexts.OPEN_PACKS.get()));
	}

	@Inject(method = "buttonClicked", at = @At("HEAD"), cancellable = true)
	private void pvpclient$openShaderPacks(ButtonWidget button, CallbackInfo ci) {
		if (button.id == PVPCLIENT$SHADER_PACKS_BUTTON) {
			minecraft.openScreen(new ShaderPacksScreen(this));
			ci.cancel();
		}
	}
}
