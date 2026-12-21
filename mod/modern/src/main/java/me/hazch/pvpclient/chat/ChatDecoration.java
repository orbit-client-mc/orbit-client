package me.hazch.pvpclient.chat;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * The time before a chat message and the repeat count after it. Only the drawn lines carry them: the stored message
 * keeps the server's text, so the log, the narrator and copying see what was sent.
 */
public final class ChatDecoration {

	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.US);
	/** A count shows from the second time a message arrives. */
	private static final int FIRST_REPEAT = 2;

	private ChatDecoration() {
	}

	/**
	 * {@code message} with its extras around it. The parts hang from an empty, unstyled root, so their grey never
	 * spills onto the message, and its click and hover events keep working.
	 */
	public static Component decorate(Component message, Extras extras) {
		if (extras.isEmpty()) {
			return message;
		}
		MutableComponent root = Component.empty();
		if (extras.time() != null) {
			root.append(grey("[" + extras.time() + "] "));
		}
		root.append(message);
		if (extras.count() >= FIRST_REPEAT) {
			root.append(grey(" (x" + extras.count() + ")"));
		}
		return root;
	}

	private static Component grey(String content) {
		return Component.literal(content).withStyle(ChatFormatting.GRAY);
	}

	/**
	 * What goes around one stored message, fixed when it arrives so that redrawing the chat keeps the same time.
	 *
	 * @param time  the time it arrived, as shown; null for none
	 * @param count how many times in a row it has arrived
	 */
	public record Extras(String time, int count) {

		/** The extras of a message arriving now. */
		public static Extras arrivingNow(boolean timestamp, int count) {
			return new Extras(timestamp ? TIME.format(LocalTime.now()) : null, count);
		}

		public boolean isEmpty() {
			return time == null && count < FIRST_REPEAT;
		}
	}
}
