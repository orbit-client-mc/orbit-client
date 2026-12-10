package me.hazch.pvpclient.shader.program;

/**
 * The shape of a number in a pack's text. Every part has a length limit: the text comes from a downloaded pack, and a pattern with
 * open-ended digit runs takes time quadratic in a long line that nearly matches.
 */
public final class Numbers {

	/** A decimal number with an optional sign and exponent: {@code 12}, {@code -0.5}, {@code .25}, {@code 1e-3}. */
	public static final String FLOAT = "[-+]?(?:[0-9]{1,30}(?:\\.[0-9]{0,30})?|\\.[0-9]{1,30})(?:[eE][-+]?[0-9]{1,4})?";

	private Numbers() {
	}
}
