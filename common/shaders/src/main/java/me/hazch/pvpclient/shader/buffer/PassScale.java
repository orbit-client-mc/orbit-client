package me.hazch.pvpclient.shader.buffer;

import java.util.Optional;
import java.util.regex.Pattern;
import me.hazch.pvpclient.shader.program.Numbers;

/**
 * The part of the screen a full-screen pass draws into, from {@code scale.<program>=<scale> [<xOffset> <yOffset>]} in
 * {@code shaders.properties}: the buffers keep their size and the pass fills a rectangle of them, {@code scale} times the
 * screen, with its corner at the offsets (as fractions of the screen). A pack uses it to make a blurred copy at a quarter
 * of the size and reads it back with scaled coordinates.
 *
 * @param scale   the size of the rectangle as a fraction of the screen, above 0 and at most 1
 * @param offsetX where the rectangle starts, as a fraction of the screen width, 0 to 1
 * @param offsetY where the rectangle starts, as a fraction of the screen height, 0 to 1
 */
public record PassScale(float scale, float offsetX, float offsetY) {

	/** The whole screen. */
	public static final PassScale FULL = new PassScale(1.0F, 0.0F, 0.0F);

	private static final Pattern NUMBER = Pattern.compile(Numbers.FLOAT);
	/** Three short numbers fit in far less; anything longer is not one. */
	private static final int MAX_TEXT_CHARS = 120;

	/** {@code x, y, width, height} in pixels for a screen of {@code width} by {@code height}; never smaller than one pixel. */
	public int[] viewport(int width, int height) {
		return new int[] {
			Math.round(offsetX * width), Math.round(offsetY * height),
			Math.max(1, Math.round(scale * width)), Math.max(1, Math.round(scale * height))};
	}

	/** One number, or three (scale and the two offsets); empty for anything else or a number out of range. */
	public static Optional<PassScale> parse(String text) {
		if (text.length() > MAX_TEXT_CHARS) {
			return Optional.empty();
		}
		String[] words = text.strip().split("\\s+");
		if (words.length != 1 && words.length != 3) {
			return Optional.empty();
		}
		float[] numbers = new float[3];
		for (int i = 0; i < words.length; i++) {
			if (!NUMBER.matcher(words[i]).matches()) {
				return Optional.empty();
			}
			numbers[i] = Float.parseFloat(words[i]);
		}
		boolean valid = numbers[0] > 0.0F && numbers[0] <= 1.0F
			&& numbers[1] >= 0.0F && numbers[1] <= 1.0F && numbers[2] >= 0.0F && numbers[2] <= 1.0F;
		return valid ? Optional.of(new PassScale(numbers[0], numbers[1], numbers[2])) : Optional.empty();
	}
}
