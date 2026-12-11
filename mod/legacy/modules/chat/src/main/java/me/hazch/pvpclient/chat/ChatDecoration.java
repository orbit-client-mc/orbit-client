package me.hazch.pvpclient.chat;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import net.minecraft.text.Formatting;
import net.minecraft.text.LiteralText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;

/** The time before a chat message and the repeat count after it. */
public final class ChatDecoration {

	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.US);

	private ChatDecoration() {
	}

	/**
	 * {@code message} with the extras around it. The parts hang from an empty, unstyled root, so their grey never
	 * spills onto the message, and its click and hover events keep working.
	 *
	 * @param timestamp whether to put the time first
	 * @param count     how many times in a row it has arrived; shown from 2 up
	 */
	public static Text decorate(Text message, boolean timestamp, int count) {
		if (!timestamp && count < 2) {
			return message;
		}
		Text root = new Decorated(message);
		if (timestamp) {
			root.append(grey("[" + TIME.format(LocalTime.now()) + "] "));
		}
		root.append(message);
		if (count > 1) {
			root.append(grey(" (x" + count + ")"));
		}
		return root;
	}

	/** The message inside what {@link #decorate} returned; anything else is returned as it is. */
	static Text original(Text shown) {
		return shown instanceof Decorated decorated ? decorated.original : shown;
	}

	private static Text grey(String content) {
		return new LiteralText(content).setStyle(new Style().setColor(Formatting.GRAY));
	}

	/** The empty root of a decorated message, which remembers what it wraps. */
	private static final class Decorated extends LiteralText {

		private final Text original;

		private Decorated(Text original) {
			super("");
			this.original = original;
		}
	}
}
