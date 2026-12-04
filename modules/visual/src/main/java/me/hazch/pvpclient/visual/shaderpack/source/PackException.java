package me.hazch.pvpclient.visual.shaderpack.source;

/**
 * A shader pack that cannot be read or is malformed. Messages can quote text from the pack, so they are shortened and
 * stripped of control and formatting characters (and the {@code §} colour prefix) before they are stored.
 */
public final class PackException extends RuntimeException {

	private static final long serialVersionUID = 1L;
	private static final int MAX_MESSAGE_LENGTH = 200;

	public PackException(String message) {
		super(clean(message));
	}

	public PackException(String message, Throwable cause) {
		super(clean(message), cause);
	}

	static String clean(String message) {
		return PackText.clean(message, MAX_MESSAGE_LENGTH);
	}
}
