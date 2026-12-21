package me.hazch.pvpclient.chat;

import net.minecraft.client.multiplayer.chat.GuiMessage;

/** The chat, as the copy click asks it; the game's chat takes it on through a mixin. */
public interface ChatMessageLookup {

	/**
	 * The stored message drawn on the row under the pointer while the chat is open, or null. The whole row counts,
	 * not only where there is text.
	 *
	 * @param x            pointer position in GUI pixels
	 * @param y            pointer position in GUI pixels
	 * @param screenHeight the screen's height in GUI pixels
	 */
	GuiMessage pvpclient$messageAt(double x, double y, int screenHeight);
}
