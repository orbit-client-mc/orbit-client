package me.hazch.pvpclient.waypoints.screen;

import java.util.ArrayList;
import java.util.List;

import me.hazch.pvpclient.gui.render.Theme;
import me.hazch.pvpclient.gui.render.UiFont;
import me.hazch.pvpclient.gui.render.UiFonts;
import me.hazch.pvpclient.gui.render.UiRenderer;
import me.hazch.pvpclient.gui.render.UiScale;

/** The few widgets of the waypoint screen, in framebuffer pixels, with the module screen's look. */
final class ScreenWidgets {

	enum Style {
		PRIMARY, OUTLINE, GHOST, DANGER
	}

	private static final int RADIUS = 6;
	private static final int BUTTON_PADDING = 10;
	private static final int BUTTON_TEXT = 12;

	private record Hit(int x, int y, int width, int height, Runnable action) {
		boolean contains(int px, int py) {
			return px >= x && py >= y && px < x + width && py < y + height;
		}
	}

	final UiRenderer renderer = new UiRenderer();
	private final List<Hit> hits = new ArrayList<>();
	private float scale = 1.0F;
	private int mouseX;
	private int mouseY;

	void begin(int width, int height, int pointerX, int pointerY) {
		scale = UiScale.of(height);
		mouseX = pointerX;
		mouseY = pointerY;
		hits.clear();
		renderer.begin(width, height);
	}

	void end() {
		renderer.end();
	}

	/** Runs what was drawn last under the pixel. */
	void press(int x, int y) {
		for (int i = hits.size() - 1; i >= 0; i--) {
			if (hits.get(i).contains(x, y)) {
				hits.get(i).action().run();
				return;
			}
		}
	}

	int px(float designPixels) {
		return Math.round(designPixels * scale);
	}

	int hairline() {
		return Math.max(1, Math.round(scale));
	}

	UiFont font(UiFonts.Face face, int designPixels) {
		return UiFonts.get(face, px(designPixels));
	}

	void onClick(int x, int y, int width, int height, Runnable action) {
		hits.add(new Hit(x, y, width, height, action));
	}

	boolean isHovered(int x, int y, int width, int height) {
		return new Hit(x, y, width, height, null).contains(mouseX, mouseY);
	}

	int buttonWidth(String label) {
		return font(UiFonts.Face.MEDIUM, BUTTON_TEXT).width(label) + 2 * px(BUTTON_PADDING);
	}

	/** A button as wide as its label; returns that width. */
	int button(String label, int x, int y, int height, Style style, Runnable action) {
		int width = buttonWidth(label);
		boolean hover = isHovered(x, y, width, height);
		int radius = px(RADIUS);
		int text = Theme.FOREGROUND;
		switch (style) {
			case PRIMARY -> {
				renderer.roundRect(x, y, width, height, radius, hover ? Theme.FOREGROUND_SOFT : Theme.ACCENT);
				text = Theme.ACCENT_FOREGROUND;
			}
			case OUTLINE -> renderer.roundRect(x, y, width, height, radius, hairline(), Theme.BORDER,
				hover ? Theme.SECONDARY : Theme.BACKGROUND);
			case GHOST, DANGER -> {
				if (hover) {
					renderer.roundRect(x, y, width, height, radius, Theme.SECONDARY);
				}
				if (style == Style.DANGER) {
					text = Theme.SNAP;
				} else if (!hover) {
					text = Theme.MUTED_FOREGROUND;
				}
			}
		}
		font(UiFonts.Face.MEDIUM, BUTTON_TEXT).drawCentered(renderer, label, x + px(BUTTON_PADDING), y, height, text);
		onClick(x, y, width, height, action);
		return width;
	}
}
