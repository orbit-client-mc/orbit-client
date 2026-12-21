package me.hazch.pvpclient.hud.element;

/** Effect levels written like vanilla: nothing for level I, then " II", " III"… */
public final class Roman {

	private static final String[] LEVELS = {"", " II", " III", " IV", " V", " VI", " VII", " VIII", " IX", " X"};

	private Roman() {
	}

	/** @param amplifier 0 for level I */
	public static String level(int amplifier) {
		if (amplifier < 0) {
			return "";
		}
		return amplifier < LEVELS.length ? LEVELS[amplifier] : " " + (amplifier + 1);
	}
}
