package me.hazch.pvpclient.gui.render;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;

/**
 * Draws the client's screens in real screen pixels (not the GUI scale): textured quads, rounded rectangles from
 * {@link CircleMask} textures and clipping. The game collects and batches them. A screen hands over the frame being
 * drawn with {@link #target}; then one frame is {@link #begin} … {@link #end}. Render thread only.
 */
public final class UiRenderer {

	private static final float MIDDLE = 0.5F;

	private static GuiGraphicsExtractor graphics;
	private static int guiScale = 1;

	private boolean clipping;

	/** Where the next frame is drawn, and how many screen pixels one GUI unit of it covers. */
	public static void target(GuiGraphicsExtractor frame, int scale) {
		graphics = frame;
		guiScale = Math.max(1, scale);
	}

	public void begin(int width, int height) {
		enterPixels();
	}

	public void end() {
		unclip();
		graphics.pose().popMatrix();
	}

	/** Only pixels inside the rectangle are drawn until {@link #unclip}. */
	public void clip(int x, int y, int width, int height) {
		unclip();
		ClipArea area = ClipArea.of(x, y, width, height, guiScale);
		// The game moves a clip by the pose and rounds it down, so it is given in plain GUI units.
		graphics.pose().popMatrix();
		graphics.enableScissor(area.x0(), area.y0(), area.x1(), area.y1());
		enterPixels();
		clipping = true;
	}

	public void unclip() {
		if (clipping) {
			graphics.disableScissor();
			clipping = false;
		}
	}

	public void rect(float x, float y, float width, float height, int argb) {
		quad(Textures.solid(), x, y, x + width, y + height, MIDDLE, MIDDLE, MIDDLE, MIDDLE, argb);
	}

	public void roundRect(float x, float y, float width, float height, float radius, int argb) {
		int r = Math.round(Math.min(radius, Math.min(width, height) / 2.0F));
		if (r < 1) {
			rect(x, y, width, height, argb);
			return;
		}
		int texture = Textures.circle(r);
		float x1 = x + r;
		float x2 = x + width - r;
		float y1 = y + r;
		float y2 = y + height - r;
		float right = x + width;
		float bottom = y + height;
		quad(texture, x, y, x1, y1, 0, 0, MIDDLE, MIDDLE, argb);
		quad(texture, x2, y, right, y1, MIDDLE, 0, 1, MIDDLE, argb);
		quad(texture, x, y2, x1, bottom, 0, MIDDLE, MIDDLE, 1, argb);
		quad(texture, x2, y2, right, bottom, MIDDLE, MIDDLE, 1, 1, argb);
		quad(texture, x1, y, x2, y1, MIDDLE, 0, MIDDLE, MIDDLE, argb);
		quad(texture, x1, y2, x2, bottom, MIDDLE, MIDDLE, MIDDLE, 1, argb);
		quad(texture, x, y1, x1, y2, 0, MIDDLE, MIDDLE, MIDDLE, argb);
		quad(texture, x2, y1, right, y2, MIDDLE, MIDDLE, 1, MIDDLE, argb);
		quad(texture, x1, y1, x2, y2, MIDDLE, MIDDLE, MIDDLE, MIDDLE, argb);
	}

	/** A rounded rectangle with a {@code border}-pixel outline; both colours opaque. */
	public void roundRect(float x, float y, float width, float height, float radius, int border, int borderArgb, int fillArgb) {
		roundRect(x, y, width, height, radius, borderArgb);
		roundRect(x + border, y + border, width - 2 * border, height - 2 * border, Math.max(0, radius - border), fillArgb);
	}

	public void image(int texture, float x, float y, float width, float height, int argb) {
		quad(texture, x, y, x + width, y + height, 0, 0, 1, 1, argb);
	}

	public void quad(int texture, float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1, int argb) {
		// Edges are rounded one by one, so that two quads sharing an edge never leave a gap.
		int left = Math.round(x0);
		int top = Math.round(y0);
		int right = Math.round(x1);
		int bottom = Math.round(y1);
		if (right <= left || bottom <= top) {
			return;
		}
		// The game layers elements by bounds in whole GUI units, which in screen pixels can end up to one unit short,
		// so a later quad may land under an earlier one it covers. A stratum each keeps them in the order drawn;
		// neighbours with the same texture are still sent to the card together.
		graphics.nextStratum();
		if (texture == Textures.solid()) {
			graphics.fill(left, top, right, bottom, argb);
			return;
		}
		Textures.Image image = Textures.image(texture);
		int width = image.width();
		int height = image.height();
		graphics.blit(RenderPipelines.GUI_TEXTURED, image.id(), left, top, u0 * width, v0 * height, right - left,
			bottom - top, Math.round((u1 - u0) * width), Math.round((v1 - v0) * height), width, height, argb);
	}

	/** From here on, one unit is one screen pixel. */
	private static void enterPixels() {
		graphics.pose().pushMatrix();
		graphics.pose().scale(1.0F / guiScale, 1.0F / guiScale);
	}
}
