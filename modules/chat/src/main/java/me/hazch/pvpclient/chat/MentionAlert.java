package me.hazch.pvpclient.chat;

import me.hazch.pvpclient.core.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sound.instance.AbstractSoundInstance;
import net.minecraft.client.sound.instance.SoundInstance;
import net.minecraft.resource.Identifier;
import net.minecraft.text.Text;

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
	public static void onMessage(Minecraft minecraft, Text message) {
		if (!ClientConfig.get(ChatOptions.MENTION)
				// Asked every time: the account button can change who is playing.
				|| !ChatMention.isMention(message.getString(), minecraft.getSession().getUsername())) {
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

	private static void play(Minecraft minecraft, Choice choice) {
		minecraft.getSoundManager().play(new FlatSound(new Identifier(choice.sound().soundId()),
			choice.volume() / PERCENT, choice.pitch() / PERCENT));
	}

	private record Choice(boolean isOn, MentionSound sound, int volume, int pitch) {

		static Choice current() {
			return new Choice(ClientConfig.get(ChatOptions.MENTION), ClientConfig.get(ChatOptions.MENTION_SOUND),
				ClientConfig.get(ChatOptions.MENTION_VOLUME), ClientConfig.get(ChatOptions.MENTION_PITCH));
		}
	}

	/** A sound without a place in the world, at a chosen volume (the game's own shortcut has it fixed). */
	private static final class FlatSound extends AbstractSoundInstance {

		private FlatSound(Identifier sound, float volume, float pitch) {
			super(sound);
			this.volume = volume;
			this.pitch = pitch;
			this.attenuation = SoundInstance.Attenuation.NONE;
		}
	}
}
