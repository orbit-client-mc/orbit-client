package me.hazch.pvpclient.gui.screen;

import java.util.ArrayList;
import java.util.List;

import me.hazch.pvpclient.gui.render.Theme;
import me.hazch.pvpclient.gui.render.UiFont;
import me.hazch.pvpclient.gui.render.UiFonts;
import me.hazch.pvpclient.gui.render.UiRenderer;
import me.hazch.pvpclient.gui.render.UiScale;

/**
 * The buttons and text of the client's smaller screens (account, cape editor, waypoints), in framebuffer pixels,
 * with the module screen's look. Each screen picks its button padding and text size. A click runs what was drawn
 * last under it. Sizes passed in are design pixels, multiplied by {@link UiScale}. Render thread only.
 */
public final class ScreenWidgets {

	/** How a button is drawn: filled, outlined, bare until hovered, or bare with a warning text. */
	public enum Style {
		PRIMARY, OUTLINE, GHOST, DANGER
	}

	private static final int RADIUS = 6;
	private static final String ELLIPSIS = "…";

	private record Hit(int x, int y, int width, int height, Runnable action) {
	}

	private final UiRenderer renderer = new UiRenderer();
	private final List<Hit> hits = new ArrayList<>();
	private final int buttonPadding;
	private final int buttonText;
	private float scale = 1.0F;
	private int mouseX;
	private int mouseY;

	/**
	 * @param buttonPadding space each side of a button's label, in design pixels
	 * @param buttonText size of a button's label, in design pixels
	 */
	public ScreenWidgets(int buttonPadding, int buttonText) {
		this.buttonPadding = buttonPadding;
		this.buttonText = buttonText;
	}

	public void begin(int width, int height, int pointerX, int pointerY) {
		scale = UiScale.of(height);
		mouseX = pointerX;
		mouseY = pointerY;
		hits.clear();
		renderer.begin(width, height);
	}

	public void end() {
		renderer.end();
	}

	public UiRenderer renderer() {
		return renderer;
	}

	/** Runs what was drawn last under the pixel; false when nothing was. */
	public boolean press(int x, int y) {
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit hit = hits.get(i);
			if (Ui.inside(x, y, hit.x(), hit.y(), hit.width(), hit.height())) {
				hit.action().run();
				return true;
			}
		}
		return false;
	}

	public int px(float designPixels) {
		return Math.round(designPixels * scale);
	}

	public int hairline() {
		return Math.max(1, Math.round(scale));
	}

	public UiFont font(UiFonts.Face face, int designPixels) {
		return UiFonts.get(face, px(designPixels));
	}

	public void onClick(int x, int y, int width, int height, Runnable action) {
		hits.add(new Hit(x, y, width, height, action));
	}

	public boolean isHovered(int x, int y, int width, int height) {
		return Ui.inside(mouseX, mouseY, x, y, width, height);
	}

	/** One line, cut with an ellipsis when it is wider than {@code width}. */
	public void text(String line, UiFonts.Face face, int size, int x, int y, int width, int argb) {
		UiFont font = font(face, size);
		String shown = line;
		if (font.width(shown) > width) {
			int length = shown.length();
			while (length > 0 && font.width(shown.substring(0, length) + ELLIPSIS) > width) {
				length--;
			}
			shown = shown.substring(0, length) + ELLIPSIS;
		}
		font.draw(renderer, shown, x, y, argb);
	}

	/**
	 * Text broken between words into at most {@code lines} lines {@code spacing} apart; what does not fit in those is
	 * cut from the last one.
	 */
	public void paragraph(String words, UiFonts.Face face, int size, int x, int y, int width, int spacing, int lines,
			int argb) {
		UiFont font = font(face, size);
		String rest = words;
		for (int line = 0; line < lines && !rest.isEmpty(); line++) {
			int end = rest.length();
			while (line < lines - 1 && font.width(rest.substring(0, end)) > width) {
				int space = rest.lastIndexOf(' ', end - 1);
				if (space <= 0) {
					break;
				}
				end = space;
			}
			text(rest.substring(0, end), face, size, x, y + line * spacing, width, argb);
			rest = rest.substring(end).stripLeading();
		}
	}

	public int buttonWidth(String label) {
		return font(UiFonts.Face.MEDIUM, buttonText).width(label) + 2 * px(buttonPadding);
	}

	/** A button as wide as its label that takes clicks; returns that width. */
	public int button(String label, int x, int y, int height, Style style, Runnable action) {
		return button(label, x, y, height, style, true, action);
	}

	/** A button as wide as its label; an inactive one is drawn dimmed and takes no clicks. Returns its width. */
	public int button(String label, int x, int y, int height, Style style, boolean active, Runnable action) {
		int width = buttonWidth(label);
		boolean hover = active && isHovered(x, y, width, height);
		int text = drawButtonFace(x, y, width, height, style, active, hover);
		font(UiFonts.Face.MEDIUM, buttonText).drawCentered(renderer, label, x + px(buttonPadding), y, height, text);
		if (active) {
			onClick(x, y, width, height, action);
		}
		return width;
	}

	/** Draws the button's shape and returns the colour its label takes. */
	private int drawButtonFace(int x, int y, int width, int height, Style style, boolean active, boolean hover) {
		int radius = px(RADIUS);
		switch (style) {
			case PRIMARY -> {
				int fill = !active ? Theme.SECONDARY : hover ? Theme.FOREGROUND_SOFT : Theme.ACCENT;
				renderer.roundRect(x, y, width, height, radius, fill);
				return active ? Theme.ACCENT_FOREGROUND : Theme.MUTED_FOREGROUND;
			}
			case OUTLINE -> {
				renderer.roundRect(x, y, width, height, radius, hairline(), Theme.BORDER,
					hover ? Theme.SECONDARY : Theme.BACKGROUND);
				return Theme.FOREGROUND;
			}
			default -> {
				if (hover) {
					renderer.roundRect(x, y, width, height, radius, Theme.SECONDARY);
				}
				if (style == Style.DANGER) {
					return Theme.SNAP;
				}
				return hover ? Theme.FOREGROUND : Theme.MUTED_FOREGROUND;
			}
		}
	}
}
