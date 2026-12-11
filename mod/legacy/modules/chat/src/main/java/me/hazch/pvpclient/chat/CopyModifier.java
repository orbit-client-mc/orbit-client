package me.hazch.pvpclient.chat;

import java.util.function.BooleanSupplier;

import net.minecraft.client.gui.screen.Screen;

/**
 * The key held with the right click to copy a message. A choice and not a key binding: in 1.8.9 a key reaches
 * only one binding, so one of ours on Ctrl would take it from sprinting.
 */
public enum CopyModifier {
	CTRL("Ctrl", Screen::isControlDown),
	SHIFT("Shift", Screen::isShiftDown),
	ALT("Alt", Screen::isAltDown);

	private final String label;
	private final BooleanSupplier down;

	CopyModifier(String label, BooleanSupplier down) {
		this.label = label;
		this.down = down;
	}

	public String label() {
		return label;
	}

	boolean isDown() {
		return down.getAsBoolean();
	}
}
