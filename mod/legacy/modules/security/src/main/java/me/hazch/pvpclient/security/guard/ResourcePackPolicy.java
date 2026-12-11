package me.hazch.pvpclient.security.guard;

import java.util.Locale;

/**
 * Decides whether a server-sent resource pack URL may be followed.
 *
 * <p>Vanilla accepts any URL scheme ({@code file://} reads local files) and resolves {@code level://} paths
 * against {@code saves/} without normalising them, so a server can probe which files exist on disk.
 */
public final class ResourcePackPolicy {

	public enum Verdict {
		/** Download over HTTP(S) through the normal, user-confirmed flow. */
		REMOTE,
		/** Load {@code saves/<world>/resources.zip} of the world being played in singleplayer. */
		LEVEL,
		/** Refuse and answer the server with a failed download. */
		REJECT
	}

	private static final String LEVEL_SCHEME = "level://";
	private static final String WORLD_PACK_FILE = "resources.zip";

	private ResourcePackPolicy() {
	}

	public static Verdict evaluate(String url, boolean singleplayer) {
		if (url == null || url.isBlank()) {
			return Verdict.REJECT;
		}
		if (url.startsWith(LEVEL_SCHEME)) {
			return singleplayer && isWorldPackPath(url.substring(LEVEL_SCHEME.length())) ? Verdict.LEVEL : Verdict.REJECT;
		}
		String lower = url.toLowerCase(Locale.ROOT);
		return lower.startsWith("https://") || lower.startsWith("http://") ? Verdict.REMOTE : Verdict.REJECT;
	}

	/** Accepts exactly {@code <worldFolder>/resources.zip}, which is what the integrated server sends. */
	private static boolean isWorldPackPath(String path) {
		int slash = path.indexOf('/');
		if (slash <= 0 || !path.substring(slash + 1).equals(WORLD_PACK_FILE)) {
			return false;
		}
		String world = path.substring(0, slash);
		return !world.isBlank()
			&& !world.equals(".")
			&& !world.equals("..")
			&& world.chars().noneMatch(c -> c == '\\' || c == ':' || c < 0x20);
	}
}
