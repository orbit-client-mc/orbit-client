package me.hazch.pvpclient.auth.mixin;

import me.hazch.pvpclient.auth.AuthModule;
import me.hazch.pvpclient.auth.AuthTexts;
import me.hazch.pvpclient.auth.LaunchSession;
import me.hazch.pvpclient.auth.ui.AccountScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.menu.TitleScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Account button in the top-right corner of the title screen. The first time, a game started without an account
 * restores the saved login.
 */
@Mixin(TitleScreen.class)
abstract class TitleScreenMixin extends Screen {

	@Unique
	private static final int PVPCLIENT$ACCOUNT_BUTTON = 0x5043;

	@Unique
	private static final int PVPCLIENT$WIDTH = 120;

	@Unique
	private static boolean pvpclient$resumed;

	@Unique
	private ButtonWidget pvpclient$accountButton;

	@Inject(method = "init", at = @At("TAIL"))
	private void pvpclient$addAccountButton(CallbackInfo ci) {
		if (!pvpclient$resumed) {
			pvpclient$resumed = true;
			// The account a launcher starts the game with is the newer choice; a saved login must not replace it.
			if (!LaunchSession.hasAccount(minecraft.getSession().getAccessToken())) {
				AuthModule.accounts().resume();
			}
		}
		buttons.add(pvpclient$accountButton = new ButtonWidget(PVPCLIENT$ACCOUNT_BUTTON, width - PVPCLIENT$WIDTH - 4, 4,
			PVPCLIENT$WIDTH, 20, pvpclient$label()));
	}

	/** The saved login may finish after the screen opened; keep the name current. */
	@Inject(method = "render", at = @At("HEAD"))
	private void pvpclient$refreshLabel(int mouseX, int mouseY, float tickDelta, CallbackInfo ci) {
		if (pvpclient$accountButton != null) {
			pvpclient$accountButton.message = pvpclient$label();
		}
	}

	@Unique
	private String pvpclient$label() {
		return AuthTexts.ACCOUNT_BUTTON.format(minecraft.getSession().getUsername());
	}

	@Inject(method = "buttonClicked", at = @At("HEAD"), cancellable = true)
	private void pvpclient$openAccounts(ButtonWidget button, CallbackInfo ci) {
		if (button.id == PVPCLIENT$ACCOUNT_BUTTON) {
			minecraft.openScreen(new AccountScreen(this));
			ci.cancel();
		}
	}
}
