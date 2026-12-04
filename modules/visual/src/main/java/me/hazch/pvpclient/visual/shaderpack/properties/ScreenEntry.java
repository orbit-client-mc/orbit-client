package me.hazch.pvpclient.visual.shaderpack.properties;

/**
 * One item of a {@code screen} list in {@code shaders.properties}.
 *
 * @param kind what the item is
 * @param name the option or screen name; empty for the kinds that have none
 */
public record ScreenEntry(Kind kind, String name) {

	public enum Kind {
		/** An option, by name. */
		OPTION,
		/** {@code [NAME]}: a link to the screen {@code screen.NAME}. */
		SCREEN,
		/** {@code <profile>}: the profile selector. */
		PROFILE,
		/** {@code <empty>}: a blank cell. */
		EMPTY,
		/** {@code *}: every option not placed on any screen. */
		REST
	}

	/** Reads one whitespace-separated item. */
	static ScreenEntry parse(String item) {
		if (item.equals("<profile>")) {
			return new ScreenEntry(Kind.PROFILE, "");
		}
		if (item.equals("<empty>")) {
			return new ScreenEntry(Kind.EMPTY, "");
		}
		if (item.equals("*")) {
			return new ScreenEntry(Kind.REST, "");
		}
		if (item.length() > 2 && item.startsWith("[") && item.endsWith("]")) {
			return new ScreenEntry(Kind.SCREEN, item.substring(1, item.length() - 1));
		}
		return new ScreenEntry(Kind.OPTION, item);
	}
}
