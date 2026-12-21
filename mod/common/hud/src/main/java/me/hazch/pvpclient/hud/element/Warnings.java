package me.hazch.pvpclient.hud.element;

/** The colours elements warn with; each returns the element's own colour while there is nothing to warn about. */
public final class Warnings {

	public static final int RED = 0xFF5555;
	public static final int YELLOW = 0xFFFF55;
	private static final int LOW_FPS = 30;
	private static final int FAIR_FPS = 60;
	private static final int FULL_MEMORY_PERCENT = 85;
	private static final int PERCENT = 100;
	private static final int ENDING_TICKS = 200;
	private static final long BLINK_MILLIS = 500;

	private Warnings() {
	}

	public static int fps(int fps, int color) {
		if (fps < LOW_FPS) {
			return RED;
		}
		return fps < FAIR_FPS ? YELLOW : color;
	}

	public static int memory(long usedBytes, long maxBytes, int color) {
		return maxBytes > 0 && usedBytes * PERCENT / maxBytes >= FULL_MEMORY_PERCENT ? RED : color;
	}

	/** An effect in its last ten seconds alternates between red and its colour. */
	public static int ending(int ticksLeft, long millis, int color) {
		return ticksLeft <= ENDING_TICKS && millis / BLINK_MILLIS % 2 == 0 ? RED : color;
	}
}
