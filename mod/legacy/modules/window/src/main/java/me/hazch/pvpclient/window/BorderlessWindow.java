package me.hazch.pvpclient.window;

import io.github.moehreag.legacylwjgl3.LegacyLWJGL3;
import me.hazch.pvpclient.core.config.ClientConfig;
import net.minecraft.client.Minecraft;

/** The borderless window option, applied once per tick so switching it in the menu works at once. */
public final class BorderlessWindow {

	private static BorderlessSwitch borderless;

	private BorderlessWindow() {
	}

	/** False when legacy-lwjgl3 was told to use GLFW; the option is then not offered. */
	static boolean supported() {
		return LegacyLWJGL3.USE_SDL;
	}

	static void tick(Minecraft minecraft) {
		if (!supported()) {
			return;
		}
		if (borderless == null) {
			borderless = new BorderlessSwitch(new SdlWindow());
		}
		borderless.update(ClientConfig.get(WindowOptions.BORDERLESS), minecraft.isFullscreen());
	}

	/** Called before the game changes in or out of fullscreen, so it saves the normal window's size. */
	public static void beforeFullscreenChange() {
		if (borderless != null) {
			borderless.leave();
		}
	}
}
