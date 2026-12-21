package me.hazch.pvpclient.chat;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ChatMentionTest {

	private static final String NAME = "Enzo_1";

	@ParameterizedTest
	@ValueSource(strings = {
		"<Bob> hola Enzo_1",
		"<Bob> enzo_1: ven",
		"Bob: ENZO_1!",
		"[MVP+] Bob: gg @Enzo_1",
		"Party > [VIP] Bob: Enzo_1 ven",
		"Bob » Enzo_1?",
		"[Rank] Bob >> (Enzo_1)",
		"Bob > ven Enzo_1",
		"[SIMP] ❤ [Owner] Bob : Enzo_1",
		"[Staff Chat] Bob: Enzo_1",
		"§6[MVP] §fBob§7: §cEn§czo_1",
		"From [VIP] Bob: te busco, Enzo_1"
	})
	void aMessageFromSomeoneElseWithTheNameIsAMention(String message) {
		assertThat(ChatMention.isMention(message, NAME)).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"<Enzo_1> hola",
		"<Enzo_1> soy Enzo_1",
		"[MVP+] Enzo_1: gg",
		"Party > [VIP] Enzo_1: soy Enzo_1",
		"§bEnzo_1 §8» §fhola Enzo_1",
		"Party » Enzo_1: hola",
		"[Lvl: 12] Enzo_1: soy Enzo_1",
		"[Lvl: 12] Enzo_1: hola",
		"To [MVP] Bob: soy Enzo_1",
		"[!L!] ★ [Developer] Enzo_1 : soy Enzo_1",
		"[Staff Chat] Enzo_1: hola"
	})
	void myOwnMessagesAreNotAMention(String message) {
		assertThat(ChatMention.isMention(message, NAME)).isFalse();
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"Enzo_1 joined the game",
		"Bob was slain by Enzo_1",
		"+10 coins! (Enzo_1)",
		" >>> [MVP++] Enzo_1 joined the lobby! <<<",
		">> Enzo_1 found a Mystery Box!",
		"[Info: Enzo_1] reconnected",
		"Vulcan > Enzo_1 failed Speed (Ground) x0.25",
		"§c§lVulcan §8> §fEnzo_1 §7failed Aim (Constant) x10.84",
		"Ganador: (Enzo_1)",
		"Perdedor: (Bot_1, Enzo_1, Bot_2)",
		"§eLíder: §fEnzo_1",
		"Miembros: Enzo_1",
		"VS: Enzo_1",
		"Winner: Enzo_1"
	})
	void aNoticeWithoutASenderIsNotAMention(String message) {
		assertThat(ChatMention.isMention(message, NAME)).isFalse();
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"Bob: Enzo_12 ven",
		"Bob: xEnzo_1 ven",
		"Bob: Enzo ven",
		"Bob: hola"
	})
	void theNameHasToBeAWholeWord(String message) {
		assertThat(ChatMention.isMention(message, NAME)).isFalse();
	}

	@Test
	void aSenderWhoseNameContainsMineIsSomeoneElse() {
		assertThat(ChatMention.isMention("Enzo_12: hola Enzo_1", NAME)).isTrue();
	}

	@Test
	void anotherNameIsMatchedAsItselfAfterTheFirst() {
		assertThat(ChatMention.isMention("Bob: hola Enzo_1", NAME)).isTrue();

		assertThat(ChatMention.isMention("Bob: hola Enzo_1", "Alex")).isFalse();
		assertThat(ChatMention.isMention("Bob: hola Alex", "Alex")).isTrue();
		assertThat(ChatMention.isMention("Bob: hola Alex", NAME)).isFalse();
	}

	@Test
	void withoutANameNothingIsAMention() {
		assertThat(ChatMention.isMention("Bob: hola", "")).isFalse();
		assertThat(ChatMention.isMention("Bob: hola", null)).isFalse();
		assertThat(ChatMention.isMention(null, NAME)).isFalse();
	}
}
