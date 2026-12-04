package me.hazch.pvpclient.chat;

import net.minecraft.text.Text;

/** The chat, as the copy click asks it. */
public interface ChatMessageLookup {

	/**
	 * The whole message drawn on the line under the pointer, or null. Takes the raw pointer position, in window
	 * pixels from the bottom left, like the game's own look-up of a clicked word.
	 */
	Text pvpclient$messageAt(int mouseX, int mouseY);
}
