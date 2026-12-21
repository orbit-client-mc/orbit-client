package me.hazch.pvpclient.network.diag;

import java.util.Locale;

/** What the ping element says. */
public final class PingText {

	static final int GOOD = 0x55FF55;
	static final int FAIR = 0xFFFF55;
	static final int BAD = 0xFF5555;
	private static final int GOOD_BELOW_MILLIS = 80;
	private static final int FAIR_BELOW_MILLIS = 150;

	private PingText() {
	}

	/** The ping the text is about: the measured one, else the player list's; NaN while neither is known. */
	public static double millis(double measuredMillis, String tabPing) {
		if (!Double.isNaN(measuredMillis)) {
			return measuredMillis;
		}
		try {
			return Integer.parseInt(tabPing);
		} catch (NumberFormatException e) {
			// "-": the player list does not know it yet.
			return Double.NaN;
		}
	}

	/** Green, yellow or red by latency; the element's own colour while it is unknown. */
	public static int color(double millis, int color) {
		if (Double.isNaN(millis)) {
			return color;
		}
		if (millis < GOOD_BELOW_MILLIS) {
			return GOOD;
		}
		return millis < FAIR_BELOW_MILLIS ? FAIR : BAD;
	}

	/**
	 * @param measuredMillis the measured round trip, NaN while there is none
	 * @param tabPing        the player list's number as text, {@code "-"} when unknown
	 */
	public static String of(double measuredMillis, String tabPing) {
		if (!Double.isNaN(measuredMillis)) {
			return String.format(Locale.ROOT, "Ping %.0f ms", measuredMillis);
		}
		return "-".equals(tabPing) ? "Ping -" : "Ping " + tabPing + " ms";
	}
}
