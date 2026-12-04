package me.hazch.pvpclient.cosmetics.screen;

import java.util.ArrayList;
import java.util.List;

import me.hazch.pvpclient.gui.render.Theme;
import me.hazch.pvpclient.gui.render.UiFont;
import me.hazch.pvpclient.gui.render.UiFonts;
import me.hazch.pvpclient.gui.render.UiRenderer;
import me.hazch.pvpclient.gui.render.UiScale;

/** The buttons and text of the cape editor, in screen pixels, with the module screen's look. */
final class EditorWidgets {

	private static final int RADIUS = 6;
	private static final int BUTTON_PADDING = 12;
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

	/** Runs what was drawn last under the pixel; false when nothing was. */
	boolean press(int x, int y) {
		for (int i = hits.size() - 1; i >= 0; i--) {
			if (hits.get(i).contains(x, y)) {
				hits.get(i).action().run();
				return true;
			}
		}
		return false;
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

	/** One line, cut with an ellipsis when it is wider than {@code width}. */
	void text(String line, UiFonts.Face face, int size, int x, int y, int width, int argb) {
		UiFont font = font(face, size);
		String shown = line;
		if (font.width(shown) > width) {
			int length = shown.length();
			while (length > 0 && font.width(shown.substring(0, length) + "…") > width) {
				length--;
			}
			shown = shown.substring(0, length) + "…";
		}
		font.draw(renderer, shown, x, y, argb);
	}

	/**
	 * Text broken between words into at most {@code lines} lines {@code spacing} apart; what does not fit in those is
	 * cut from the last one.
	 */
	void paragraph(String words, UiFonts.Face face, int size, int x, int y, int width, int spacing, int lines,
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

	void onClick(int x, int y, int width, int height, Runnable action) {
		hits.add(new Hit(x, y, width, height, action));
	}

	int buttonWidth(String label) {
		return font(UiFonts.Face.MEDIUM, BUTTON_TEXT).width(label) + 2 * px(BUTTON_PADDING);
	}

	/** A button as wide as its label, filled when {@code isPrimary} and outlined otherwise; returns that width. */
	int button(String label, int x, int y, int height, boolean isPrimary, Runnable action) {
		int width = buttonWidth(label);
		boolean isHovered = new Hit(x, y, width, height, null).contains(mouseX, mouseY);
		int text;
		if (isPrimary) {
			renderer.roundRect(x, y, width, height, px(RADIUS), isHovered ? Theme.FOREGROUND_SOFT : Theme.ACCENT);
			text = Theme.ACCENT_FOREGROUND;
		} else {
			renderer.roundRect(x, y, width, height, px(RADIUS), hairline(), Theme.BORDER,
				isHovered ? Theme.SECONDARY : Theme.BACKGROUND);
			text = Theme.FOREGROUND;
		}
		font(UiFonts.Face.MEDIUM, BUTTON_TEXT).drawCentered(renderer, label, x + px(BUTTON_PADDING), y, height, text);
		onClick(x, y, width, height, action);
		return width;
	}
}
