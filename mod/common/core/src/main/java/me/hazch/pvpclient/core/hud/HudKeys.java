package me.hazch.pvpclient.core.hud;

/**
 * How a HUD element's option keys are made from its prefix, the same in both clients so the box, text and rainbow
 * options of every element keep the keys players already saved.
 */
public final class HudKeys {

	private HudKeys() {
	}

	/** {@code prefix + suffix}, or the suffix alone, in camel case, when there is no prefix. */
	public static String key(String prefix, String suffix) {
		return prefix.isEmpty() ? Character.toLowerCase(suffix.charAt(0)) + suffix.substring(1) : prefix + suffix;
	}
}
