package me.hazch.pvpclient.chat;

import com.mojang.blaze3d.platform.InputConstants;
import me.hazch.pvpclient.core.config.ClientConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Copies a chat message: with the chat open, the chosen modifier plus a right click on any of its lines. */
public final class ChatCopy {

	private ChatCopy() {
	}

	/** Whether this click asks to copy the message under the pointer. */
	public static boolean isCopyClick(MouseButtonEvent click) {
		return click.button() == InputConstants.MOUSE_BUTTON_RIGHT && ClientConfig.get(ChatOptions.COPY)
			&& isDown(ClientConfig.get(ChatOptions.COPY_MODIFIER), click);
	}

	/** The click itself says which modifiers were down. */
	private static boolean isDown(CopyModifier modifier, InputWithModifiers input) {
		return switch (modifier) {
			case CTRL -> input.hasControlDown();
			case SHIFT -> input.hasShiftDown();
			case ALT -> input.hasAltDown();
		};
	}

	/** Puts the message on the clipboard and says so above the hotbar, which leaves the chat as it was. */
	public static void copy(Minecraft minecraft, Component message) {
		String text = plain(message);
		if (text.isEmpty()) {
			return;
		}
		minecraft.keyboardHandler.setClipboard(text);
		minecraft.gui.hud.setOverlayMessage(Component.literal(ChatTexts.COPIED.get()), false);
	}

	/** The message as plain text, without the colour codes some servers still write into it. */
	static String plain(Component message) {
		String text = ChatFormatting.stripFormatting(message.getString());
		return text == null ? "" : text;
	}
}
