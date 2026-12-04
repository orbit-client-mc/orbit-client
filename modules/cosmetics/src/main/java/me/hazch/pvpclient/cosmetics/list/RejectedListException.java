package me.hazch.pvpclient.cosmetics.list;

/** A list the client will not use. The message says why and never quotes what the list held. */
public final class RejectedListException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public RejectedListException(String reason) {
		super(reason);
	}
}
