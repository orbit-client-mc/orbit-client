package me.hazch.pvpclient.chat;

import me.hazch.pvpclient.core.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** Plays the chosen sound when a chat message mentions the player (see {@link ChatMention}). Client thread only. */
public final class MentionAlert {

	/** Several mentions in a row sound once. */
	private static final long COOLDOWN_NANOS = 1_000_000_000L;
	private static final float PERCENT = 100.0F;

	private static long lastPlayed;
	private static boolean hasPlayed;
	/** The sound settings as last seen, to play a preview when the player changes them. */
	private static Choice seen;

	private MentionAlert() {
	}

	/** A message arriving in the chat, as the server sent it. */
	public static void onMessage(Minecraft minecraft, Component message) {
		if (!ClientConfig.get(ChatOptions.MENTION)
				// Asked every time: the account can change between sessions.
				|| !ChatMention.isMention(message.getString(), minecraft.getUser().getName())) {
			return;
		}
		long now = System.nanoTime();
		if (hasPlayed && now - lastPlayed < COOLDOWN_NANOS) {
			return;
		}
		hasPlayed = true;
		lastPlayed = now;
		play(minecraft, Choice.current());
	}

	/** Once per tick: after the sound, its volume or its pitch changes, plays it so that the player hears it. */
	static void tick(Minecraft minecraft) {
		Choice choice = Choice.current();
		if (choice.equals(seen)) {
			return;
		}
		boolean isChange = seen != null;
		seen = choice;
		if (isChange && choice.isOn()) {
			play(minecraft, choice);
		}
	}

	/** A sound without a place in the world, at the chosen volume (the game's default for these is a quarter). */
	private static void play(Minecraft minecraft, Choice choice) {
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(event(choice.sound()), choice.pitch() / PERCENT,
			choice.volume() / PERCENT));
	}

	/** The sounds 1.8.9 offered, under their current names. */
	private static SoundEvent event(MentionSound sound) {
		return switch (sound) {
			case ORB -> SoundEvents.EXPERIENCE_ORB_PICKUP;
			case LEVEL_UP -> SoundEvents.PLAYER_LEVELUP;
			case PLING -> SoundEvents.NOTE_BLOCK_PLING.value();
			case ARROW -> SoundEvents.ARROW_HIT_PLAYER;
			case ANVIL -> SoundEvents.ANVIL_LAND;
		};
	}

	private record Choice(boolean isOn, MentionSound sound, int volume, int pitch) {

		static Choice current() {
			return new Choice(ClientConfig.get(ChatOptions.MENTION), ClientConfig.get(ChatOptions.MENTION_SOUND),
				ClientConfig.get(ChatOptions.MENTION_VOLUME), ClientConfig.get(ChatOptions.MENTION_PITCH));
		}
	}
}
