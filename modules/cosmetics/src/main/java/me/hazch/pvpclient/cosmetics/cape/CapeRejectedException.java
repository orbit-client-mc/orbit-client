package me.hazch.pvpclient.cosmetics.cape;

import me.hazch.pvpclient.core.lang.LangText;

/**
 * A file that cannot be a cape. The message is the reason, in the player's language: a text of the catalog is
 * resolved each time it is asked for, so a reason kept on screen follows a change of language.
 */
public final class CapeRejectedException extends Exception {

	private static final long serialVersionUID = 1L;
	private static final Object[] NO_VALUES = {};

	/** Null for a reason given as it is. */
	private final transient LangText text;
	private final transient Object[] values;

	public CapeRejectedException(String reason) {
		super(reason);
		this.text = null;
		this.values = NO_VALUES;
	}

	/** @param values what fills the markers of {@code reason} */
	public CapeRejectedException(LangText reason, Object... values) {
		super(LangText.fill(reason.fallback(), values));
		this.text = reason;
		this.values = values.clone();
	}

	public CapeRejectedException(LangText reason, Throwable cause) {
		super(reason.fallback(), cause);
		this.text = reason;
		this.values = NO_VALUES;
	}

	@Override
	public String getMessage() {
		return text == null ? super.getMessage() : text.format(values);
	}
}
