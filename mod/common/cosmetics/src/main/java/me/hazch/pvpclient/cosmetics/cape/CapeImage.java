package me.hazch.pvpclient.cosmetics.cape;

import java.awt.image.BufferedImage;
import java.util.List;

/**
 * A decoded cape: the faces, already cut and sized, and how long each one shows. A still image has one frame.
 *
 * @param delaysMillis one per frame; the caller must not change it
 */
public record CapeImage(List<BufferedImage> frames, int[] delaysMillis) {

	public CapeImage {
		frames = List.copyOf(frames);
		if (frames.isEmpty() || frames.size() != delaysMillis.length) {
			throw new IllegalArgumentException("A cape needs at least one frame, and a delay for each");
		}
	}
}
