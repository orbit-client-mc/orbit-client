package me.hazch.pvpclient.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import net.minecraft.text.LiteralText;
import net.minecraft.text.Text;
import me.hazch.pvpclient.core.module.Setting;
import org.junit.jupiter.api.Test;

class ChatCopyTest {

	@Test
	void copiesEveryPartOfTheMessageWithoutColourCodes() {
		Text message = new LiteralText("§6[VIP] §fSteve: ").append(new LiteralText("§ahola"));

		assertThat(ChatCopy.plain(message)).isEqualTo("[VIP] Steve: hola");
	}

	@Test
	void theTimeAndRepeatCountAddedByTheClientAreNotCopied() {
		Text shown = ChatDecoration.decorate(new LiteralText("gg"), true, 3);

		assertThat(shown.getString()).isNotEqualTo("gg");
		assertThat(ChatCopy.plain(shown)).isEqualTo("gg");
	}

	@Test
	void theChatModuleDeclaresValidCards() {
		assertThatCode(() -> new ChatModule().features()).doesNotThrowAnyException();
		assertThat(new ChatModule().features()).extracting(feature -> feature.id())
			.containsExactly("chat", "chatCopy", "chatMention");
		assertThat(new ChatModule().features()).flatExtracting(feature -> feature.settings())
			.allSatisfy(setting -> assertThat(LegacyChatOptions.ALL).contains(((Setting) setting).option()));
	}
}
