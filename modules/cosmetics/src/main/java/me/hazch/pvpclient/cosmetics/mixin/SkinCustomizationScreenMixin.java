package me.hazch.pvpclient.cosmetics.mixin;

import me.hazch.pvpclient.cosmetics.CapeFeature;
import me.hazch.pvpclient.cosmetics.CosmeticsTexts;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.menu.options.SkinCustomizationScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A button under "Done" on the game's skin options, where the "Cape" switch is, that opens the cape editor. */
@Mixin(SkinCustomizationScreen.class)
public abstract class SkinCustomizationScreenMixin extends Screen {

	/** The game's "Done" button of this screen. */
	@Unique
	private static final int DONE_ID = 200;
	/** Far from the ids the game gives its own buttons here. */
	@Unique
	private static final int EDIT_CAPE_ID = 0x4F524243;
	@Unique
	private static final int ROW = 24;
	@Unique
	private static final int WIDTH = 200;
	@Unique
	private static final int HEIGHT = 20;

	@Inject(method = "init()V", at = @At("TAIL"))
	private void pvpclient$addCapeButton(CallbackInfo info) {
		int y = this.height / 6;
		for (ButtonWidget button : this.buttons) {
			if (button.id == DONE_ID) {
				y = button.y + ROW;
			}
		}
		this.buttons.add(new ButtonWidget(EDIT_CAPE_ID, this.width / 2 - WIDTH / 2, y, WIDTH, HEIGHT,
			CosmeticsTexts.EDIT_CAPE_BUTTON.get()));
	}

	@Inject(method = "buttonClicked(Lnet/minecraft/client/gui/widget/ButtonWidget;)V", at = @At("HEAD"),
		cancellable = true)
	private void pvpclient$openCapeEditor(ButtonWidget button, CallbackInfo info) {
		if (button.active && button.id == EDIT_CAPE_ID) {
			CapeFeature.openEditor(this);
			info.cancel();
		}
	}
}
