package me.hazch.pvpclient.cosmetics.cape;

/**
 * The rectangle of the source image that ends up on the cape, in source pixels. It has the cape's shape, and when the
 * image is zoomed out it reaches past the image's edges.
 */
public record CapeView(double x, double y, double width, double height) {

	/** A cape's face is 10 wide by 16 tall. */
	private static final int SHAPE_WIDTH = 5;
	private static final int SHAPE_HEIGHT = 8;

	public static CapeView of(int sourceWidth, int sourceHeight, CapeFraming framing) {
		double filling = Math.min(sourceWidth, (double) sourceHeight * SHAPE_WIDTH / SHAPE_HEIGHT);
		double width = filling * CapeFraming.FILL / framing.zoomPercent();
		double height = width * SHAPE_HEIGHT / SHAPE_WIDTH;
		return new CapeView((sourceWidth - width) * framing.xPercent() / CapeFraming.END,
			(sourceHeight - height) * framing.yPercent() / CapeFraming.END, width, height);
	}
}
