package me.hazch.pvpclient.chat;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;

/**
 * Options of the chat that both clients have, stored under {@code "chat"} in {@code pvpclient.json}. Declared once
 * here so the keys, defaults and ranges are the same file on 1.8.9 and 26.3; an option only one client has stays in
 * that client.
 */
public final class ChatOptions {

	/** The section of {@code pvpclient.json} the chat's options live under. */
	public static final String SECTION = "chat";
	/** Vanilla keeps this many messages. */
	public static final int VANILLA_HISTORY = 100;
	private static final int MAX_HISTORY = 1000;
	private static final int DEFAULT_HISTORY = 300;

	/** Master switch: off, the chat is vanilla's. */
	public static final Option.Bool ENABLED = Option.bool(SECTION, "enabled", false);
	public static final Option.Bool TIMESTAMPS = Option.bool(SECTION, "timestamps", true);
	/** Identical messages in a row show once with a count. */
	public static final Option.Bool STACK = Option.bool(SECTION, "stack", true);
	public static final Option.IntRange HISTORY = Option.intRange(SECTION, "history", VANILLA_HISTORY, MAX_HISTORY,
		DEFAULT_HISTORY);

	/** Copying messages with the mouse; it works with or without {@link #ENABLED}. */
	public static final Option.Bool COPY = Option.bool(SECTION, "copy", true);
	public static final Option.Choice<CopyModifier> COPY_MODIFIER =
		Option.choice(SECTION, "copyModifier", CopyModifier.class, CopyModifier.CTRL);

	/** A sound when someone names the player; it works with or without {@link #ENABLED}. */
	public static final Option.Bool MENTION = Option.bool(SECTION, "mention", false);
	public static final Option.Choice<MentionSound> MENTION_SOUND =
		Option.choice(SECTION, "mentionSound", MentionSound.class, MentionSound.ORB);
	public static final Option.IntRange MENTION_VOLUME = Option.intRange(SECTION, "mentionVolume", 10, 100, 100);
	/** Percent of the sound's own pitch; the game plays nothing outside 50 to 200. */
	public static final Option.IntRange MENTION_PITCH = Option.intRange(SECTION, "mentionPitch", 50, 200, 100);

	/** The options above; a client registers these plus its own. */
	public static final List<Option<?>> ALL = List.of(ENABLED, TIMESTAMPS, STACK, HISTORY, COPY, COPY_MODIFIER,
		MENTION, MENTION_SOUND, MENTION_VOLUME, MENTION_PITCH);

	private ChatOptions() {
	}
}
