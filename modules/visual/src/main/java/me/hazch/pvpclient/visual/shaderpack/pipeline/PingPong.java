package me.hazch.pvpclient.visual.shaderpack.pipeline;

import java.util.Collection;

/**
 * Which of its two textures each colour buffer is read from. A pass reads the <em>main</em> texture of every buffer
 * and writes the <em>alternate</em> one of the buffers it outputs to; once it is done those buffers swap, so the
 * next pass reads what was just written. Buffers a pass does not output keep their texture. Immutable: each swap
 * gives a new value.
 *
 * @param swapped bit {@code b} is set when buffer {@code b} currently reads from its second texture
 */
public record PingPong(int swapped) {

	public static final PingPong INITIAL = new PingPong(0);

	/** 0 or 1: the texture of {@code buffer} that passes read. */
	public int mainSlot(int buffer) {
		return (swapped >> buffer) & 1;
	}

	/** 0 or 1: the texture of {@code buffer} that a pass writes. */
	public int altSlot(int buffer) {
		return 1 - mainSlot(buffer);
	}

	/** The state once a pass has written {@code written}. */
	public PingPong afterPass(Collection<Integer> written) {
		int flips = 0;
		for (int buffer : written) {
			flips |= 1 << buffer;
		}
		return new PingPong(swapped ^ flips);
	}
}
