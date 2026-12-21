package me.hazch.pvpclient.chat;

import static org.assertj.core.api.Assertions.assertThat;

import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import org.junit.jupiter.api.Test;

class ChatRepeatsTest {

	private static final GuiMessageTag SYSTEM = new GuiMessageTag(0xD0D0D0, null, null, "System");
	private static final GuiMessageTag NOT_SECURE = new GuiMessageTag(0xD0D0D0, null, null, "Not Secure");
	private static final MessageSignature SIGNATURE = new MessageSignature(new byte[MessageSignature.BYTES]);

	private static GuiMessage message(String text, MessageSignature signature, GuiMessageSource source,
			GuiMessageTag tag) {
		return new GuiMessage(0, Component.literal(text), signature, source, tag);
	}

	private static GuiMessage server(String text) {
		return message(text, null, GuiMessageSource.SYSTEM_SERVER, SYSTEM);
	}

	@Test
	void identicalUnsignedMessagesStack() {
		assertThat(ChatRepeats.canStack(server("gg"), server("gg"))).isTrue();
	}

	@Test
	void aSignedMessageNeverStacksOnEitherSide() {
		GuiMessage signed = message("gg", SIGNATURE, GuiMessageSource.PLAYER, null);
		GuiMessage unsigned = message("gg", null, GuiMessageSource.PLAYER, null);

		assertThat(ChatRepeats.canStack(signed, unsigned)).isFalse();
		assertThat(ChatRepeats.canStack(unsigned, signed)).isFalse();
		assertThat(ChatRepeats.canStack(signed, signed)).isFalse();
	}

	@Test
	void anotherSourceTagOrTextDoesNotStack() {
		assertThat(ChatRepeats.canStack(server("gg"), message("gg", null, GuiMessageSource.PLAYER, SYSTEM))).isFalse();
		assertThat(ChatRepeats.canStack(server("gg"),
			message("gg", null, GuiMessageSource.SYSTEM_SERVER, NOT_SECURE))).isFalse();
		assertThat(ChatRepeats.canStack(server("gg"), server("gl"))).isFalse();
	}

	@Test
	void theSameWordsInAnotherColourDoNotStack() {
		GuiMessage red = new GuiMessage(0, Component.literal("gg").withColor(0xFF0000), null,
			GuiMessageSource.SYSTEM_SERVER, SYSTEM);

		assertThat(ChatRepeats.canStack(server("gg"), red)).isFalse();
	}
}
