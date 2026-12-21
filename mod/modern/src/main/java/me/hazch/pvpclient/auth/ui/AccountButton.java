package me.hazch.pvpclient.auth.ui;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import me.hazch.pvpclient.auth.AuthModule;
import me.hazch.pvpclient.auth.AuthTexts;
import me.hazch.pvpclient.auth.LaunchSession;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.network.chat.Component;

/**
 * Account button in the top-right corner of the title screen. The first time, a game started without an account
 * restores the saved login. The title and multiplayer screens are also where a login that finished elsewhere is
 * put into use.
 */
public final class AccountButton {

	private static final int WIDTH = 120;
	private static final int HEIGHT = 20;
	private static final int MARGIN = 4;

	private static boolean isResumed;

	private AccountButton() {
	}

	/**
	 * @param onMenuShown told on the client thread whenever the title or multiplayer screen opens
	 * @param isTitleStale asked every tick of the title screen; true makes it again (once per account change)
	 */
	public static void install(Consumer<Minecraft> onMenuShown, BooleanSupplier isTitleStale) {
		ScreenEvents.AFTER_INIT.register((minecraft, screen, width, height) -> {
			if (screen instanceof TitleScreen || screen instanceof JoinMultiplayerScreen) {
				onMenuShown.accept(minecraft);
			}
			if (screen instanceof TitleScreen) {
				resumeOnce(minecraft);
				addButton(minecraft, screen, width, isTitleStale);
			}
		});
	}

	private static void resumeOnce(Minecraft minecraft) {
		if (isResumed) {
			return;
		}
		isResumed = true;
		// The account a launcher starts the game with is the newer choice; a saved login must not replace it.
		if (!LaunchSession.hasAccount(minecraft.getUser().getAccessToken())) {
			AuthModule.accounts().resume();
		}
	}

	private static void addButton(Minecraft minecraft, Screen screen, int width, BooleanSupplier isTitleStale) {
		Button button = Button.builder(label(minecraft), pressed -> minecraft.gui.setScreen(new AccountScreen(screen)))
			.bounds(width - WIDTH - MARGIN, MARGIN, WIDTH, HEIGHT)
			.build();
		Screens.getWidgets(screen).add(button);
		ScreenEvents.afterTick(screen).register(shown -> {
			// Made again outside init: the old one holds the previous account's Realms and friends objects.
			if (minecraft.gui.screen() == shown && isTitleStale.getAsBoolean()) {
				minecraft.gui.setScreen(new TitleScreen());
				return;
			}
			// The saved login may finish after the screen opened; keep the name current.
			button.setMessage(label(minecraft));
		});
	}

	private static Component label(Minecraft minecraft) {
		return Component.literal(AuthTexts.ACCOUNT_BUTTON.format(minecraft.getUser().getName()));
	}
}
