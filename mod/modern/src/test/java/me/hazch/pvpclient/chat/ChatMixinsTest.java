package me.hazch.pvpclient.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;

import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import org.junit.jupiter.api.Test;

/** Loading the two game classes applies their mixins, which fails here if a target moved. */
class ChatMixinsTest {

	private static String[] methodNames(Class<?> type) {
		return Arrays.stream(type.getDeclaredMethods()).map(Method::getName).toArray(String[]::new);
	}

	@Test
	void theChatIsHooked() {
		assertThat(methodNames(ChatComponent.class))
			.anyMatch(name -> name.contains("pvpclient$onArrival"))
			.anyMatch(name -> name.contains("pvpclient$decorate"))
			.anyMatch(name -> name.contains("pvpclient$history"));
		assertThat(ChatMessageLookup.class).isAssignableFrom(ChatComponent.class);
	}

	@Test
	void theChatScreenIsHooked() {
		assertThat(methodNames(ChatScreen.class)).anyMatch(name -> name.contains("pvpclient$copyMessage"));
	}
}
