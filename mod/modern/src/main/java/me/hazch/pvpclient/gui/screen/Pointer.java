package me.hazch.pvpclient.gui.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;

/** The mouse in screen pixels, which is what the client's screens are laid out in, and the modifier keys. */
public final class Pointer {

	private Pointer() {
	}

	public static int x(Minecraft minecraft) {
		Window window = minecraft.getWindow();
		return (int) (minecraft.mouseHandler.xpos() * window.getWidth() / Math.max(1, window.getScreenWidth()));
	}

	public static int y(Minecraft minecraft) {
		Window window = minecraft.getWindow();
		return (int) (minecraft.mouseHandler.ypos() * window.getHeight() / Math.max(1, window.getScreenHeight()));
	}

	/** The screen pixel under a mouse event, whose position comes in GUI units. */
	public static int eventX(Minecraft minecraft, double guiX) {
		Window window = minecraft.getWindow();
		return (int) (guiX * window.getWidth() / Math.max(1, window.getGuiScaledWidth()));
	}

	public static int eventY(Minecraft minecraft, double guiY) {
		Window window = minecraft.getWindow();
		return (int) (guiY * window.getHeight() / Math.max(1, window.getGuiScaledHeight()));
	}

	static boolean isDown(Minecraft minecraft, int key) {
		return InputConstants.isKeyDown(key);
	}

	static boolean isShiftDown(Minecraft minecraft) {
		return isDown(minecraft, InputConstants.KEY_LSHIFT) || isDown(minecraft, InputConstants.KEY_RSHIFT);
	}

	static boolean isControlDown(Minecraft minecraft) {
		return isDown(minecraft, InputConstants.KEY_LCONTROL) || isDown(minecraft, InputConstants.KEY_RCONTROL);
	}
}
