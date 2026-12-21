package me.hazch.pvpclient.chat;

import me.hazch.pvpclient.core.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Formatting;
import net.minecraft.text.Text;

/** Copies a chat message: with the chat open, the chosen modifier plus a right click on any of its lines. */
public final class ChatCopy {

	private static final int RIGHT_BUTTON = 1;

	private ChatCopy() {
	}

	/** Whether this click asks to copy the message under the pointer. */
	public static boolean isCopyClick(int button) {
		return button == RIGHT_BUTTON && ClientConfig.get(ChatOptions.COPY)
			&& isDown(ClientConfig.get(ChatOptions.COPY_MODIFIER));
	}

	private static boolean isDown(CopyModifier modifier) {
		return switch (modifier) {
			case CTRL -> Screen.isControlDown();
			case SHIFT -> Screen.isShiftDown();
			case ALT -> Screen.isAltDown();
		};
	}

	/** Puts the message on the clipboard and says so above the hotbar, which leaves the chat as it was. */
	public static void copy(Minecraft minecraft, Text shown) {
		String text = plain(shown);
		if (text.isEmpty()) {
			return;
		}
		Screen.setClipboard(text);
		minecraft.gui.setOverlayMessage(ChatTexts.COPIED.get(), false);
	}

	/** The message as the server sent it, as plain text: no time, repeat count or colour codes. */
	static String plain(Text shown) {
		return Formatting.strip(ChatDecoration.original(shown).getString());
	}
}
