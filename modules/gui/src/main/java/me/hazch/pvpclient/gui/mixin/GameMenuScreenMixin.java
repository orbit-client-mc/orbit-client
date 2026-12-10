package me.hazch.pvpclient.gui.mixin;

import me.hazch.pvpclient.gui.GameGuiTexts;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.menu.GameMenuScreen;
import net.minecraft.client.gui.screen.menu.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * "Server List" in the free row of the pause menu (between Achievements/Stats and Options): the multiplayer list
 * over the game, which goes on until another server is joined ({@link MultiplayerScreenMixin}).
 */
@Mixin(GameMenuScreen.class)
abstract class GameMenuScreenMixin extends Screen {

	@Unique
	private static final int PVPCLIENT$SERVERS_BUTTON = 0x504D;

	/** Vanilla rows are 24 apart from height / 4 + 8; the one at + 56 is empty. */
	@Unique
	private static final int PVPCLIENT$ROW_OFFSET = 56;

	@Inject(method = "init", at = @At("TAIL"))
	private void pvpclient$addServerListButton(CallbackInfo ci) {
		buttons.add(new ButtonWidget(PVPCLIENT$SERVERS_BUTTON, width / 2 - 100, height / 4 + PVPCLIENT$ROW_OFFSET,
			GameGuiTexts.SERVER_LIST.get()));
	}

	@Inject(method = "buttonClicked", at = @At("HEAD"), cancellable = true)
	private void pvpclient$openServerList(ButtonWidget button, CallbackInfo ci) {
		if (button.id == PVPCLIENT$SERVERS_BUTTON) {
			minecraft.openScreen(new MultiplayerScreen(this));
			ci.cancel();
		}
	}
}
