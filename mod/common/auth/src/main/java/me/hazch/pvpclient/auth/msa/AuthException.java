package me.hazch.pvpclient.auth.msa;

/** A login failure with a message meant for the player; never contains tokens. */
public final class AuthException extends Exception {

	public AuthException(String message) {
		super(message);
	}

	public AuthException(String message, Throwable cause) {
		super(message, cause);
	}
}
