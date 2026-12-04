package me.hazch.pvpclient.visual.shaderpack.pipeline;

/**
 * The time counters packs read: {@code frameTimeCounter} (seconds, wrapped so a float keeps its precision),
 * {@code frameTime} (the last frame's length) and {@code frameCounter}.
 *
 * <p>The wrap values (an hour, and 720720 frames) are the ones shader packs are written against; the format notes
 * this was built from do not give them.
 *
 * @param timeCounter seconds since the pack was loaded, modulo {@link #TIME_WRAP}
 * @param frameTime   the length of the last frame in seconds
 * @param frames      frames drawn, modulo {@link #FRAME_WRAP}
 */
public record FrameClock(float timeCounter, float frameTime, int frames) {

	public static final float TIME_WRAP = 3600.0F;
	public static final int FRAME_WRAP = 720_720;
	private static final double NANOS_PER_SECOND = 1.0E9;
	/** A frame longer than this (a stall, a debugger) counts as this long, so animations do not jump. */
	private static final double LONGEST_FRAME_SECONDS = 1.0;

	public static final FrameClock START = new FrameClock(0.0F, 0.0F, 0);

	/** The clock after a frame that took {@code frameNanos}. */
	public FrameClock advance(long frameNanos) {
		double seconds = Math.min(Math.max(frameNanos, 0L) / NANOS_PER_SECOND, LONGEST_FRAME_SECONDS);
		float counter = (float) ((timeCounter + seconds) % TIME_WRAP);
		return new FrameClock(counter, (float) seconds, (frames + 1) % FRAME_WRAP);
	}
}
