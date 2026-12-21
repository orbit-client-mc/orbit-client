package me.hazch.pvpclient.chat;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Whether a chat line mentions the player. Servers write chat as plain text in many shapes, so a line counts when it
 * has a sender ({@code Bob: …}, {@code <Bob> …}, {@code Bob » …}) and the name is a whole word in what comes after.
 * A line whose sender part holds the name is the player's own message, which the server sends back, and so is one
 * that starts with {@code To }, a whisper they sent. Notices without a sender (joins, kills, rewards) never count:
 * in a game they name the player all the time. Neither do the known notices that look like chat: a result such as
 * {@code Winner: Bob}, or an alert about the player behind an arrow ({@code Vulcan > Bob failed …}). Other notices
 * written like a chat line ({@code KOTH » Bob …}) cannot be told apart from one.
 */
public final class ChatMention {

	private static final Pattern COLOR_CODE = Pattern.compile("§.");
	/** Ranks and tags such as {@code [Lvl: 12]}: what they hold never ends the sender. */
	private static final Pattern TAG = Pattern.compile("(?<=\\[)[^\\[\\]]+(?=\\])");
	private static final Pattern COLON = Pattern.compile(": ");
	/** A longer run such as {@code >>>} is a banner's decoration, not the end of a sender. */
	private static final Pattern GUILLEMET = Pattern.compile("»|(?<!>)>> ");
	private static final Pattern ARROW = Pattern.compile("(?<![>-])> ");
	/**
	 * Tried in this order, whatever comes first in the line: in {@code Party » Bob: hi} the sender ends at the colon.
	 * A name before the colon is then never missed, at the price of {@code Bob » Enzo: come} not counting.
	 */
	private static final List<Pattern> SENDER_ENDS = List.of(COLON, GUILLEMET, ARROW);
	/** The game's own {@code <Bob> hi}: here the arrow ends the sender, whatever the message holds. */
	private static final String VANILLA_OPENING = "<";
	private static final List<Pattern> VANILLA_ENDS = List.of(ARROW);
	private static final String OUTGOING_WHISPER = "To ";
	private static final Pattern SOMEONE = Pattern.compile("[A-Za-z0-9_]");
	/** What stands before the colon in results and lists, in lower case; no player writes under these. */
	private static final Set<String> LABELS = Set.of("ganador", "ganadores", "perdedor", "perdedores", "líder",
		"lider", "miembros", "vs", "winner", "winners", "loser", "losers", "leader", "members");

	/** The player's name as a whole word; the name rarely changes, so it is compiled once per name, not per line. */
	private record NameWord(String name, Pattern word) {
	}

	/** Replaced as a whole, so a reader on another thread always sees a name with its own pattern. */
	private static volatile NameWord lastName;

	private ChatMention() {
	}

	public static boolean isMention(String message, String name) {
		if (message == null || name == null || name.isBlank()) {
			return false;
		}
		String text = COLOR_CODE.matcher(message).replaceAll("");
		if (text.startsWith(OUTGOING_WHISPER)) {
			return false;
		}
		// The same length as the text, so that positions in one are positions in the other.
		String untagged = TAG.matcher(text).replaceAll(tag -> "#".repeat(tag.group().length()));
		boolean isVanilla = text.startsWith(VANILLA_OPENING);
		for (Pattern pattern : isVanilla ? VANILLA_ENDS : SENDER_ENDS) {
			Matcher end = pattern.matcher(untagged);
			if (end.find()) {
				Pattern word = wordFor(name);
				String said = text.substring(end.end());
				// Behind a lone arrow, a text that opens with the name is about the player, not to them.
				boolean isAlert = !isVanilla && pattern == ARROW && word.matcher(said.stripLeading()).lookingAt();
				return !isAlert && isNamedByAnother(text.substring(0, end.start()), said, word);
			}
		}
		return false;
	}

	private static Pattern wordFor(String name) {
		NameWord cached = lastName;
		if (cached == null || !cached.name().equals(name)) {
			cached = new NameWord(name, Pattern.compile("(?<![A-Za-z0-9_])" + Pattern.quote(name) + "(?![A-Za-z0-9_])",
				Pattern.CASE_INSENSITIVE));
			lastName = cached;
		}
		return cached.word();
	}

	private static boolean isNamedByAnother(String sender, String said, Pattern name) {
		return SOMEONE.matcher(sender).find() && !LABELS.contains(sender.strip().toLowerCase(Locale.ROOT))
			&& !name.matcher(sender).find() && name.matcher(said).find();
	}
}
