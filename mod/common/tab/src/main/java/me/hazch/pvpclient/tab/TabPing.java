package me.hazch.pvpclient.tab;

/** How a player's ping is shown in the list. A negative ping means the server does not know it. */
public final class TabPing {

	static final int GOOD = 0x55FF55;
	static final int FAIR = 0xFFFF55;
	static final int POOR = 0xFFAA00;
	static final int BAD = 0xFF5555;

	/** The widest label {@link #label} can write, to size the column. */
	public static final String WIDEST_LABEL = "999+";

	private static final int FAIR_FROM = 75;
	private static final int POOR_FROM = 150;
	private static final int BAD_FROM = 300;
	private static final int MAX_SHOWN = 999;

	private TabPing() {
	}

	/** Whether the player chose not to see a ping this good. {@code threshold} 0 hides nothing. */
	public static boolean isHidden(int ping, int threshold) {
		return ping >= 0 && ping < threshold;
	}

	public static String label(int ping) {
		if (ping < 0) {
			return "?";
		}
		return ping > MAX_SHOWN ? WIDEST_LABEL : String.valueOf(ping);
	}

	public static int color(int ping) {
		if (ping < 0 || ping >= BAD_FROM) {
			return BAD;
		}
		if (ping >= POOR_FROM) {
			return POOR;
		}
		return ping >= FAIR_FROM ? FAIR : GOOD;
	}
}
