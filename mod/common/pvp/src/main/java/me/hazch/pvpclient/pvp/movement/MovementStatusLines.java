package me.hazch.pvpclient.pvp.movement;

import java.util.List;

/**
 * Every set of lines the movement status element can show, made once for one way of writing the three texts (and
 * again when the language changes), so that choosing them each frame allocates nothing.
 */
public record MovementStatusLines(List<String> sprint, List<String> always, List<String> sneak, List<String> both,
		List<String> alwaysAndSneak) {

	private static final List<String> NONE = List.of();

	public static MovementStatusLines of(String sprintLatched, String sprintAlways, String sneakLatched) {
		return new MovementStatusLines(List.of(sprintLatched), List.of(sprintAlways), List.of(sneakLatched),
			List.of(sprintLatched, sneakLatched), List.of(sprintAlways, sneakLatched));
	}

	/** The same texts, each between square brackets. */
	public static MovementStatusLines inBrackets(String sprintLatched, String sprintAlways, String sneakLatched) {
		return of(bracketed(sprintLatched), bracketed(sprintAlways), bracketed(sneakLatched));
	}

	/** The lines for what is on; none when nothing is. Always sprinting wins over a latched sprint. */
	public List<String> showing(boolean alwaysSprint, boolean sprintLatched, boolean sneakLatched) {
		if (alwaysSprint) {
			return sneakLatched ? alwaysAndSneak : always;
		}
		if (sprintLatched) {
			return sneakLatched ? both : sprint;
		}
		return sneakLatched ? sneak : NONE;
	}

	private static String bracketed(String text) {
		return "[" + text + "]";
	}
}
