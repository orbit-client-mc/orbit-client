package me.hazch.pvpclient.cosmetics.cape;

/**
 * How the player placed their image on the cape.
 *
 * @param zoomPercent   100 fills the cape with the largest piece that fits; more is closer, less shows more of the
 *                      image and leaves room around it
 * @param xPercent      where along the width: 0 is the left end, 100 the right one
 * @param yPercent      the same, from the top down
 * @param backgroundRgb the colour of the room around an image that does not cover the cape
 */
public record CapeFraming(int zoomPercent, int xPercent, int yPercent, int backgroundRgb) {

	public static final int MIN_ZOOM = 10;
	public static final int MAX_ZOOM = 800;
	public static final int MIDDLE = 50;
	public static final int END = 100;
	public static final int FILL = 100;
	/** The largest piece that fits, from the middle. */
	public static final CapeFraming CENTERED = new CapeFraming(FILL, MIDDLE, MIDDLE, 0);
	private static final double ZOOM_STEP = 1.1;

	public CapeFraming {
		if (zoomPercent < MIN_ZOOM || zoomPercent > MAX_ZOOM || xPercent < 0 || xPercent > END || yPercent < 0
				|| yPercent > END) {
			throw new IllegalArgumentException("Framing out of range: " + zoomPercent + " " + xPercent + " " + yPercent);
		}
	}

	/** The closest zoom at which the whole image is on the cape. */
	public static int wholeZoom(int sourceWidth, int sourceHeight) {
		CapeView filling = CapeView.of(sourceWidth, sourceHeight, CENTERED);
		double zoom = FILL * Math.min(filling.width() / sourceWidth, filling.height() / sourceHeight);
		// Rounded down: a little closer would leave an edge of the image out.
		return Math.clamp((int) Math.floor(zoom + 1e-9), MIN_ZOOM, MAX_ZOOM);
	}

	public CapeFraming zoomedTo(int percent) {
		return new CapeFraming(Math.clamp(percent, MIN_ZOOM, MAX_ZOOM), xPercent, yPercent, backgroundRgb);
	}

	/** {@code notches} steps of the mouse wheel; positive is closer. Each is a tenth, and at least one. */
	public CapeFraming zoomedBy(int notches) {
		double scaled = zoomPercent * Math.pow(ZOOM_STEP, notches);
		int next = (int) Math.round(Math.clamp(scaled, 0, MAX_ZOOM));
		if (next == zoomPercent && notches != 0) {
			next += Integer.signum(notches);
		}
		return zoomedTo(next);
	}

	/**
	 * This framing after the image is dragged with the pointer.
	 *
	 * @param across how far right the pointer moved, as a part of the width of the cape on screen
	 * @param down   how far down, as a part of its height
	 */
	public CapeFraming dragged(double across, double down, int sourceWidth, int sourceHeight) {
		CapeView view = CapeView.of(sourceWidth, sourceHeight, this);
		return new CapeFraming(zoomPercent, moved(xPercent, -across * view.width(), sourceWidth - view.width()),
			moved(yPercent, -down * view.height(), sourceHeight - view.height()), backgroundRgb);
	}

	/**
	 * @param shift how far the view moves, in source pixels
	 * @param room  how far it travels from 0 to 100 percent; negative when it is larger than the image
	 */
	private static int moved(int percent, double shift, double room) {
		if (Math.abs(room) < 0.5) {
			return percent;
		}
		return (int) Math.round(Math.clamp(percent + END * shift / room, 0, END));
	}
}
