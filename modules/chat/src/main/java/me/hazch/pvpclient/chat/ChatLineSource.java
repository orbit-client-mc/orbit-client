package me.hazch.pvpclient.chat;

import net.minecraft.text.Text;

/**
 * What a drawn chat line remembers: the whole message it was wrapped from. The game keeps no link between the
 * two, and several messages often arrive in the same tick.
 */
public interface ChatLineSource {

	/** Null for a line added without one. */
	Text pvpclient$source();

	void pvpclient$setSource(Text message);
}
