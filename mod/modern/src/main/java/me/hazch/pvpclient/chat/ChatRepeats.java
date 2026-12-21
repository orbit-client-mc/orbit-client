package me.hazch.pvpclient.chat;

import java.util.Objects;

import net.minecraft.client.multiplayer.chat.GuiMessage;

/** Which stored chat messages may show as one with a count. */
public final class ChatRepeats {

	private ChatRepeats() {
	}

	/**
	 * Whether {@code next} may replace {@code previous} as a repeat: both unsigned, from the same source, with the
	 * same tag and the same text and style. Taking out a signed message would lose the signature the server names
	 * when it deletes that message.
	 */
	public static boolean canStack(GuiMessage previous, GuiMessage next) {
		return previous.signature() == null && next.signature() == null && previous.source() == next.source()
			&& Objects.equals(previous.tag(), next.tag()) && previous.content().equals(next.content());
	}
}
