package me.hazch.pvpclient.visual.shaderpack.source;

import java.util.Collection;

/**
 * Makes text that came from a pack, or from the graphics driver while compiling it, fit to show or log: control and
 * formatting characters, line and paragraph separators, private-use and unassigned characters, the {@code §} colour
 * prefix and {@code $} (which log layouts may treat as a lookup) become {@code ?}, and the length is capped.
 */
public final class PackText {

	/** How many problems of one kind are kept; a hostile pack can make millions. */
	public static final int MAX_PROBLEMS = 50;
	/** The longest problem message kept. */
	public static final int MAX_PROBLEM_LENGTH = 200;
	private static final String MORE_PROBLEMS = "More problems were found and are not listed";

	private PackText() {
	}

	/** {@code text} with unsafe characters replaced by {@code ?}, cut to {@code maxLength} characters plus {@code ...}. */
	public static String clean(String text, int maxLength) {
		StringBuilder out = new StringBuilder(Math.min(text.length(), maxLength + 3));
		for (int i = 0; i < text.length(); i++) {
			if (out.length() >= maxLength) {
				return out.append("...").toString();
			}
			char c = text.charAt(i);
			out.append(isUnsafe(c) ? '?' : c);
		}
		return out.toString();
	}

	/**
	 * Like {@link #clean}, for text a pack's language file shows in a menu: the colour and format codes ({@code §} and the letter
	 * after it) are taken out first instead of becoming {@code ?}.
	 */
	public static String display(String text, int maxLength) {
		StringBuilder plain = new StringBuilder(text.length());
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c == '\u00a7') {
				i++;
			} else {
				plain.append(c);
			}
		}
		return clean(plain.toString(), maxLength);
	}

	/**
	 * Adds {@code message}, cleaned, to {@code problems} unless {@link #MAX_PROBLEMS} are already there; the first one
	 * that does not fit is replaced by a single note saying there are more.
	 */
	public static void addProblem(Collection<String> problems, String message) {
		if (problems.size() < MAX_PROBLEMS) {
			problems.add(clean(message, MAX_PROBLEM_LENGTH));
		} else if (problems.size() == MAX_PROBLEMS) {
			problems.add(MORE_PROBLEMS);
		}
	}

	private static boolean isUnsafe(char c) {
		if (c == '§' || c == '$' || Character.isISOControl(c)) {
			return true;
		}
		return switch (Character.getType(c)) {
			case Character.FORMAT, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR, Character.PRIVATE_USE,
				Character.UNASSIGNED -> true;
			default -> false;
		};
	}
}
