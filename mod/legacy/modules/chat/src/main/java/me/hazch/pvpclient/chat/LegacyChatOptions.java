package me.hazch.pvpclient.chat;

import java.util.List;
import java.util.stream.Stream;

import me.hazch.pvpclient.core.config.Option;

/**
 * The chat options only 1.8.9 has, next to the shared {@link ChatOptions}. 26.3 has no background option: the game's
 * own Chat Settings already have the text background opacity.
 */
public final class LegacyChatOptions {

	/** Percent of vanilla's line background; 0 removes it. */
	public static final Option.IntRange BACKGROUND = Option.intRange(ChatOptions.SECTION, "background", 0, 100, 100);

	/** Every option of the 1.8.9 chat: the shared ones and {@link #BACKGROUND}. */
	public static final List<Option<?>> ALL = Stream.concat(ChatOptions.ALL.stream(), Stream.<Option<?>>of(BACKGROUND))
		.toList();

	private LegacyChatOptions() {
	}
}
