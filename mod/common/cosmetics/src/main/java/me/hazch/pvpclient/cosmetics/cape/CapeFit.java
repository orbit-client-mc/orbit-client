package me.hazch.pvpclient.cosmetics.cape;

/**
 * Which part of a source image is used, how large the cape's face is made and where on it that part goes. The face is
 * what looks sharp on screen without taking more memory than allowed, and never larger than the source gives.
 *
 * @param cropX        the part of the source that shows, in its pixels
 * @param width        of the face
 * @param targetX      where on the face that part goes; the whole face unless the image is zoomed out
 */
public record CapeFit(int cropX, int cropY, int cropWidth, int cropHeight, int width, int height, int targetX,
		int targetY, int targetWidth, int targetHeight) {

	/** Frames an animation keeps at most. */
	public static final int MAX_FRAMES = 200;
	/** Pixels all the frames of an animation add up to at most: 32 MB, some 43 MB with mipmaps. */
	public static final long ANIMATION_PIXELS = 8_000_000;
	private static final int STILL_WIDTH = 640;
	private static final int ANIMATION_WIDTH = 320;
	private static final int SHAPE_WIDTH = 5;
	private static final int SHAPE_HEIGHT = 8;
	/** Keeps a position that should be whole from falling a pixel short. */
	private static final double ROUNDING = 1e-6;

	/** The largest piece of the cape's shape, from the middle. */
	public static CapeFit of(int sourceWidth, int sourceHeight, int frames) {
		return of(sourceWidth, sourceHeight, frames, CapeFraming.CENTERED);
	}

	public static CapeFit of(int sourceWidth, int sourceHeight, int frames, CapeFraming framing) {
		CapeView view = CapeView.of(sourceWidth, sourceHeight, framing);
		int largest = STILL_WIDTH;
		if (frames > 1) {
			double share = (double) ANIMATION_PIXELS / frames;
			largest = (int) Math.min(ANIMATION_WIDTH, Math.sqrt(share * SHAPE_WIDTH / SHAPE_HEIGHT));
		}
		int width = Math.clamp(floor(view.width()), 1, largest);
		// Rounded down, so that frames at the largest width never add up to more than allowed.
		int height = Math.clamp(floor(view.height()), 1, Math.max(1, width * SHAPE_HEIGHT / SHAPE_WIDTH));

		int left = Math.min(sourceWidth - 1, floor(Math.max(0, view.x())));
		int top = Math.min(sourceHeight - 1, floor(Math.max(0, view.y())));
		int right = Math.max(left + 1, floor(Math.min(sourceWidth, view.x() + view.width())));
		int bottom = Math.max(top + 1, floor(Math.min(sourceHeight, view.y() + view.height())));

		// Where the part that shows falls on the face. Anything outside the image is left for the background.
		int targetX = Math.clamp(Math.round((Math.max(0, view.x()) - view.x()) * width / view.width()), 0, width - 1);
		int targetY = Math.clamp(Math.round((Math.max(0, view.y()) - view.y()) * height / view.height()), 0, height - 1);
		int targetRight = Math.clamp(
			Math.round((Math.min(sourceWidth, view.x() + view.width()) - view.x()) * width / view.width()),
			targetX + 1, width);
		int targetBottom = Math.clamp(
			Math.round((Math.min(sourceHeight, view.y() + view.height()) - view.y()) * height / view.height()),
			targetY + 1, height);
		return new CapeFit(left, top, right - left, bottom - top, width, height, targetX, targetY,
			targetRight - targetX, targetBottom - targetY);
	}

	/** False when there is room around the image, to be filled with the background colour. */
	public boolean coversTheCape() {
		return targetWidth == width && targetHeight == height;
	}

	private static int floor(double value) {
		return (int) Math.floor(value + ROUNDING);
	}
}
