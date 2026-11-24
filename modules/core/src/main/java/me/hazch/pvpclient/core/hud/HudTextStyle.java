package me.hazch.pvpclient.core.hud;

import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.Setting;
import net.minecraft.client.gui.GuiElement;
import net.minecraft.client.render.TextRenderer;

/**
 * The configurable look of a text HUD element, drawn with the vanilla font: colour, shadow and an optional dark
 * background with its opacity. Its options live under {@code <section>.<prefix>…} in {@code pvpclient.json}; the
 * owning module lists {@link #options()} and shows {@link #settings()}.
 */
public final class HudTextStyle {

	public static final int LINE_HEIGHT = 10;
	private static final int PADDING = 2;
	private static final int PERCENT = 100;
	private static final int ALPHA_MAX = 255;
	private static final int OPAQUE = 0xFF000000;

	private final Option.Rgb color;
	private final Option.Bool shadow;
	private final Option.Bool background;
	private final Option.IntRange backgroundOpacity;

	private HudTextStyle(Option.Rgb color, Option.Bool shadow, Option.Bool background, Option.IntRange backgroundOpacity) {
		this.color = color;
		this.shadow = shadow;
		this.background = background;
		this.backgroundOpacity = backgroundOpacity;
	}

	public static HudTextStyle of(String section, String prefix, int defaultColor, boolean defaultBackground) {
		return new HudTextStyle(
			Option.rgb(section, prefix + "Color", defaultColor),
			Option.bool(section, prefix + "Shadow", true),
			Option.bool(section, prefix + "Background", defaultBackground),
			Option.intRange(section, prefix + "BackgroundOpacity", 0, PERCENT, 40));
	}

	public List<Option<?>> options() {
		return List.of(color, shadow, background, backgroundOpacity);
	}

	public List<Setting> settings() {
		return List.of(
			Setting.of(color, "Color del texto"),
			Setting.of(shadow, "Sombra del texto"),
			Setting.of(background, "Fondo"),
			Setting.of(backgroundOpacity, "Opacidad del fondo", "%"));
	}

	public int color() {
		return ClientConfig.get(color);
	}

	/** Space around the text when the background is on. */
	public int padding() {
		return ClientConfig.get(background) ? PADDING : 0;
	}

	public int width(TextRenderer text, List<String> lines) {
		int widest = 0;
		for (String line : lines) {
			widest = Math.max(widest, text.getWidth(line));
		}
		return widest + 2 * padding();
	}

	public int height(List<String> lines) {
		return lines.size() * LINE_HEIGHT - 1 + 2 * padding();
	}

	/** Background (if on) over the whole box, then the lines, left or right aligned. */
	public void draw(TextRenderer text, List<String> lines, int width, boolean alignRight) {
		drawBackground(width, height(lines));
		int padding = padding();
		int y = padding;
		for (String line : lines) {
			int x = alignRight ? width - padding - text.getWidth(line) : padding;
			drawText(text, line, x, y, color());
			y += LINE_HEIGHT;
		}
	}

	public void drawBackground(int width, int height) {
		if (ClientConfig.get(background)) {
			int alpha = ClientConfig.get(backgroundOpacity) * ALPHA_MAX / PERCENT;
			GuiElement.fill(0, 0, width, height, alpha << 24);
		}
	}

	public void drawText(TextRenderer text, String line, int x, int y, int rgb) {
		text.draw(line, (float) x, (float) y, OPAQUE | rgb, ClientConfig.get(shadow));
	}
}
