package me.hazch.pvpclient.cosmetics.cape;

/** A file that cannot be a cape. The message is the reason, in the player's language. */
public final class CapeRejectedException extends Exception {

	private static final long serialVersionUID = 1L;

	public CapeRejectedException(String reason) {
		super(reason);
	}

	public CapeRejectedException(String reason, Throwable cause) {
		super(reason, cause);
	}
}
