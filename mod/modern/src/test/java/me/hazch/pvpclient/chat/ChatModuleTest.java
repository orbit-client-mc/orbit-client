package me.hazch.pvpclient.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;

import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.Setting;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

class ChatModuleTest {

	@Test
	void theCardsKeepTheIdsOf189AndShowOnlyDeclaredOptions() {
		assertThat(new ChatModule().features()).extracting(Feature::id)
			.containsExactly("chat", "chatCopy", "chatMention");
		assertThat(new ChatModule().features()).flatExtracting(Feature::settings)
			.allSatisfy(setting -> assertThat(ChatOptions.ALL).contains(((Setting) setting).option()));
	}

	@Test
	void noTwoOptionsShareAKeyAndTheBackgroundIsLeftToTheGame() {
		Set<String> paths = new HashSet<>();

		assertThat(ChatOptions.ALL).allSatisfy(option -> assertThat(paths.add(option.path())).as(option.path()).isTrue());
		assertThat(paths).doesNotContain("chat.background");
	}

	@Test
	void copiesEveryPartOfTheMessageWithoutColourCodes() {
		Component message = Component.literal("§6[VIP] §fSteve: ").append(Component.literal("§ahola"));

		assertThat(ChatCopy.plain(message)).isEqualTo("[VIP] Steve: hola");
	}

	@Test
	void theTimeGoesFirstAndTheCountLast() {
		Component shown = ChatDecoration.decorate(Component.literal("gg"), new ChatDecoration.Extras("12:34", 3));

		assertThat(shown.getString()).isEqualTo("[12:34] gg (x3)");
	}

	@Test
	void aFirstMessageWithoutTimeIsLeftAsItIs() {
		Component message = Component.literal("gg");

		assertThat(ChatDecoration.decorate(message, new ChatDecoration.Extras(null, 1))).isSameAs(message);
		assertThat(ChatDecoration.Extras.arrivingNow(false, 1).isEmpty()).isTrue();
		assertThat(ChatDecoration.Extras.arrivingNow(true, 1).time()).matches("\\d\\d:\\d\\d");
	}
}
