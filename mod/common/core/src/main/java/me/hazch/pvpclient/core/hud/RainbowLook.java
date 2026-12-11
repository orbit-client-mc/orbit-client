package me.hazch.pvpclient.core.hud;

/**
 * One way of looking like a rainbow. The colour depends only on the time and the place, so two elements with the
 * same look move together.
 *
 * @param speed from {@code HudRainbow.MIN_SPEED} to {@code HudRainbow.MAX_SPEED}
 */
public record RainbowLook(RainbowStyle style, RainbowPalette palette, int speed) {

	/** One turn at speed 1. */
	private static final long SLOWEST_TURN_MILLIS = 30_000;
	/** GUI pixels from a colour of the wave to the next time it shows. */
	static final float WAVE_WIDTH = 120.0F;
	private static final float TURN_PER_LINE = 0.125F;
	static final int STEPS_PER_TURN = 8;

	/**
	 * The colour at a time and a place, {@code 0xRRGGBB}.
	 *
	 * @param x    GUI pixels from the left of the element
	 * @param line which line of text, from 0
	 */
	public int color(long millis, float x, int line) {
		long turnMillis = SLOWEST_TURN_MILLIS / speed;
		float turn = Math.floorMod(millis, turnMillis) / (float) turnMillis;
		float position = switch (style) {
			case SOLID -> turn;
			// Cut to one wave first, so that places a wave apart get exactly the same colour.
			case WAVE -> turn - x % WAVE_WIDTH / WAVE_WIDTH;
			case LINES -> turn + line * TURN_PER_LINE;
			case STEPS -> (int) (turn * STEPS_PER_TURN) / (float) STEPS_PER_TURN;
		};
		return palette.rgb(position - (float) Math.floor(position));
	}

	/** Whether letters of one line differ, so that they have to be drawn one by one. */
	public boolean variesAlongALine() {
		return style == RainbowStyle.WAVE;
	}
}
