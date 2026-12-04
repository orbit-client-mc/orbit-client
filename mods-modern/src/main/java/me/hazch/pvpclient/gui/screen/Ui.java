package me.hazch.pvpclient.gui.screen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleConsumer;

import me.hazch.pvpclient.gui.render.Icon;
import me.hazch.pvpclient.gui.render.Textures;
import me.hazch.pvpclient.gui.render.Theme;
import me.hazch.pvpclient.gui.render.UiFont;
import me.hazch.pvpclient.gui.render.UiFonts;
import me.hazch.pvpclient.gui.render.UiFonts.Face;
import me.hazch.pvpclient.gui.render.UiRenderer;
import me.hazch.pvpclient.gui.render.UiScale;

/**
 * Drawing context shared by the client's screens: the renderer, the UI scale and the shadcn-style widgets
 * (switch, slider, buttons, badges). Each widget records where it was drawn, so a click is matched to the widget
 * drawn last (on top) under it. Sizes passed in are design pixels, multiplied by {@link UiScale}.
 */
final class Ui {

	private static final float SWITCH_SECONDS = 0.06F;
	private static final float NANOS_PER_SECOND = 1.0e9F;
	private static final float MAX_FRAME_SECONDS = 0.1F;

	private record Hit(float x, float y, float width, float height, Runnable click, DoubleConsumer drag, float trackX,
			float trackWidth) {
		boolean contains(int px, int py) {
			return px >= x && py >= y && px < x + width && py < y + height;
		}

		double fraction(int px) {
			return trackWidth <= 0 ? 0 : Math.max(0, Math.min(1, (px - trackX) / trackWidth));
		}
	}

	private record Clip(float x, float y, float right, float bottom) {
	}

	private final UiRenderer renderer = new UiRenderer();
	private final List<Hit> hits = new ArrayList<>();
	private final Map<String, Float> switchPositions = new HashMap<>();
	private Hit dragging;
	private Clip clip;
	private float scale = 1.0F;
	private long lastFrame;
	private float frameSeconds;

	void begin(int width, int height) {
		scale = UiScale.of(height);
		long now = System.nanoTime();
		frameSeconds = lastFrame == 0 ? 0.0F : Math.min(MAX_FRAME_SECONDS, (now - lastFrame) / NANOS_PER_SECOND);
		lastFrame = now;
		hits.clear();
		clip = null;
		renderer.begin(width, height);
	}

	void end() {
		renderer.end();
	}

	UiRenderer renderer() {
		return renderer;
	}

	// Input.

	void onClick(float x, float y, float width, float height, Runnable action) {
		addHit(x, y, width, height, action, null, x, width);
	}

	/** Draws, and takes clicks, only inside the rectangle until {@link #unclip}. */
	void clip(int x, int y, int width, int height) {
		renderer.clip(x, y, width, height);
		clip = new Clip(x, y, x + width, y + height);
	}

	void unclip() {
		renderer.unclip();
		clip = null;
	}

	private void addHit(float x, float y, float width, float height, Runnable click, DoubleConsumer drag, float trackX,
			float trackWidth) {
		float left = x;
		float top = y;
		float right = x + width;
		float bottom = y + height;
		if (clip != null) {
			left = Math.max(left, clip.x());
			top = Math.max(top, clip.y());
			right = Math.min(right, clip.right());
			bottom = Math.min(bottom, clip.bottom());
		}
		if (right > left && bottom > top) {
			hits.add(new Hit(left, top, right - left, bottom - top, click, drag, trackX, trackWidth));
		}
	}

	/** Runs what was drawn on top under the pixel; returns false when nothing was. */
	boolean press(int x, int y) {
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit hit = hits.get(i);
			if (hit.contains(x, y)) {
				if (hit.drag() != null) {
					dragging = hit;
					hit.drag().accept(hit.fraction(x));
				} else {
					hit.click().run();
				}
				return true;
			}
		}
		return false;
	}

	/** Call every frame with the pointer; ends the drag when the button is up. */
	void drag(int x, boolean buttonDown) {
		if (dragging == null) {
			return;
		}
		if (buttonDown) {
			dragging.drag().accept(dragging.fraction(x));
		} else {
			dragging = null;
		}
	}

	boolean isDragging() {
		return dragging != null;
	}

	// Units.

	int px(float designPixels) {
		return Math.round(designPixels * scale);
	}

	int border() {
		return Math.max(1, Math.round(scale));
	}

	UiFont font(Face face, int designPixels) {
		return UiFonts.get(face, px(designPixels));
	}

	static boolean inside(int px, int py, int x, int y, int width, int height) {
		return px >= x && py >= y && px < x + width && py < y + height;
	}

	// Widgets.

	void icon(Icon icon, int x, int y, int size, int argb) {
		renderer.image(Textures.icon(icon, size), x, y, size, size, argb);
	}

	/** On/off switch whose thumb slides between states; {@code key} keeps its animation across frames. */
	void toggleSwitch(String key, boolean on, int x, int y, int width, int height) {
		float target = on ? 1.0F : 0.0F;
		float position = switchPositions.getOrDefault(key, target);
		position += (target - position) * (1.0F - (float) Math.exp(-frameSeconds / SWITCH_SECONDS));
		if (Math.abs(target - position) < 0.01F) {
			position = target;
		}
		switchPositions.put(key, position);
		renderer.roundRect(x, y, width, height, height / 2.0F, Theme.mix(Theme.SWITCH_OFF, Theme.ACCENT, position));
		int inset = px(2);
		int thumb = height - 2 * inset;
		float thumbX = x + inset + position * (width - 2 * inset - thumb);
		renderer.roundRect(Math.round(thumbX), y + inset, thumb, thumb, thumb / 2.0F,
			Theme.mix(Theme.FOREGROUND, Theme.ACCENT_FOREGROUND, position));
	}

	/** Horizontal slider, {@code fraction} 0..1; dragging it reports new fractions. */
	void slider(int x, int y, int width, double fraction, DoubleConsumer onFraction) {
		int track = px(6);
		int thumb = px(16);
		int hitHeight = px(20);
		int trackY = y + (hitHeight - track) / 2;
		float filled = (float) (width * Math.max(0, Math.min(1, fraction)));
		renderer.roundRect(x, trackY, width, track, track / 2.0F, Theme.SECONDARY);
		renderer.roundRect(x, trackY, Math.max(track, filled), track, track / 2.0F, Theme.ACCENT);
		float thumbX = Math.max(x, Math.min(x + width - thumb, x + filled - thumb / 2.0F));
		renderer.roundRect(thumbX, y + (hitHeight - thumb) / 2.0F, thumb, thumb, thumb / 2.0F, border() * 2,
			Theme.ACCENT, Theme.BACKGROUND);
		// While the button is held after pressing here, the pointer's x is reported as 0..1 along the track.
		addHit(x - thumb / 2.0F, y, width + thumb, hitHeight, null, onFraction, x, width);
	}

	/** Button sized to its label; returns its width. Primary is filled, otherwise ghost (outline when {@code outline}). */
	int button(String label, Icon icon, int x, int y, int height, boolean primary, boolean outline, boolean active,
			int mouseX, int mouseY, Runnable action) {
		UiFont font = font(primary ? Face.SEMIBOLD : Face.MEDIUM, 13);
		int iconSize = px(14);
		int padding = px(12);
		int width = buttonWidth(label, icon, primary);
		boolean hover = inside(mouseX, mouseY, x, y, width, height);
		int text;
		if (primary) {
			renderer.roundRect(x, y, width, height, px(6), hover ? Theme.FOREGROUND_SOFT : Theme.ACCENT);
			text = Theme.ACCENT_FOREGROUND;
		} else {
			int fill = active || hover ? Theme.SECONDARY : Theme.BACKGROUND;
			if (outline) {
				renderer.roundRect(x, y, width, height, px(6), border(), Theme.BORDER, fill);
			} else if (active || hover) {
				renderer.roundRect(x, y, width, height, px(6), fill);
			}
			text = active || hover || outline ? Theme.FOREGROUND : Theme.MUTED_FOREGROUND;
		}
		int textX = x + padding;
		if (icon != null) {
			icon(icon, textX, y + (height - iconSize) / 2, iconSize, text);
			textX += iconSize + px(6);
		}
		font.drawCentered(renderer, label, textX, y, height, text);
		onClick(x, y, width, height, action);
		return width;
	}

	/** An empty label with an icon gives a button with just the icon, centred. */
	int buttonWidth(String label, Icon icon, boolean primary) {
		UiFont font = font(primary ? Face.SEMIBOLD : Face.MEDIUM, 13);
		int iconWidth = icon == null ? 0 : px(14) + (label.isEmpty() ? 0 : px(6));
		return font.width(label) + iconWidth + 2 * px(12);
	}

	/** Rectangle outline drawn inside the box. */
	void outline(int x, int y, int width, int height, int thickness, int argb) {
		renderer.rect(x, y, width, thickness, argb);
		renderer.rect(x, y + height - thickness, width, thickness, argb);
		renderer.rect(x, y + thickness, thickness, height - 2 * thickness, argb);
		renderer.rect(x + width - thickness, y + thickness, thickness, height - 2 * thickness, argb);
	}

	/** Square ghost button with an icon. */
	void iconButton(Icon icon, int x, int y, int size, int mouseX, int mouseY, Runnable action) {
		boolean hover = inside(mouseX, mouseY, x, y, size, size);
		if (hover) {
			renderer.roundRect(x, y, size, size, px(6), Theme.SECONDARY);
		}
		int iconSize = px(16);
		icon(icon, x + (size - iconSize) / 2, y + (size - iconSize) / 2, iconSize, hover ? Theme.FOREGROUND : Theme.MUTED_FOREGROUND);
		onClick(x, y, size, size, action);
	}

	/** A pill with a border; returns its right edge. */
	int badge(String text, int x, int y, int height, int borderColor, int fill, int textColor) {
		UiFont font = font(Face.MEDIUM, 11);
		int width = font.width(text) + px(14);
		renderer.roundRect(x, y, width, height, height / 2.0F, border(), borderColor, fill);
		font.drawCentered(renderer, text, x + px(7), y, height, textColor);
		return x + width;
	}

	void kbd(UiFont font, String text, int x, int y, int height, int width) {
		renderer.roundRect(x, y, width, height, px(5), border(), Theme.BORDER, Theme.MUTED);
		font.drawCentered(renderer, text, x + (width - font.width(text)) / 2.0F, y, height, Theme.FOREGROUND_SOFT);
	}

	/** Dialog surface: background, border and a soft shadow. */
	void surface(int x, int y, int width, int height, int radius) {
		int shadow = px(10);
		renderer.roundRect(x - shadow / 2.0F, y, width + shadow, height + shadow, radius + shadow / 2.0F, Theme.SHADOW);
		renderer.roundRect(x, y, width, height, radius, border(), Theme.BORDER, Theme.BACKGROUND);
	}
}
