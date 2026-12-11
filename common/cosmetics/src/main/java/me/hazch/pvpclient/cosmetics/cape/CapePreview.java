package me.hazch.pvpclient.cosmetics.cape;

import java.awt.image.BufferedImage;

/**
 * What the editor draws while the player places their image: all of it (a GIF's first frame), the right way up and
 * made small, with the size of the real one, which the framing is worked out from.
 */
public record CapePreview(BufferedImage image, int sourceWidth, int sourceHeight) {
}
