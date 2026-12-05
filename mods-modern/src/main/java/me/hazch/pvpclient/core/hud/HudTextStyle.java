package me.hazch.pvpclient.core.hud;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.Setting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The configurable text of a HUD element, drawn with the vanilla font: colour, shadow and an optional rainbow
 * ({@link HudRainbow}). Its options live under {@code <section>.<prefix>…} in {@code pvpclient.json}; the owning
 * module lists {@link #options()} and shows {@link #settings()}. The box behind the text is the element's
 * {@link HudFrame}.
 */
public final class HudTextStyle {

	public static final int LINE_HEIGHT = 10;
	/**
	 * Passed where a colour goes: draw in the style's own colour, rainbow included. Elements with warnings pass it as
	 * the colour to use while there is nothing to warn about.
	 */
	public static final int STYLED = -1;
	private static final int OPAQUE = 0xFF000000;
	private static final char FORMAT_CODE = '§';
	/** ASCII and Latin-1, which holds the accented letters of Spanish. */
	private static final int CACHED_LETTERS = 256;
	/** One-letter strings, so that drawing letter by letter every frame makes no garbage. Render thread only. */
	private static final String[] LETTERS = new String[CACHED_LETTERS];

	private final Option.Rgb color;
	private final Option.Bool shadow;
	private final Option.Bool chroma;
	private final HudRainbow rainbow;

	private HudTextStyle(Option.Rgb color, Option.Bool shadow, Option.Bool chroma, HudRainbow rainbow) {
		this.color = color;
		this.shadow = shadow;
		this.chroma = chroma;
		this.rainbow = rainbow;
	}

	public static HudTextStyle of(String section, String prefix, int defaultColor) {
		return of(section, prefix, defaultColor, true);
	}

	public static HudTextStyle of(String section, String prefix, int defaultColor, boolean defaultShadow) {
		Objects.requireNonNull(prefix, "prefix");
		return new HudTextStyle(
			Option.rgb(section, HudFrame.key(prefix, "Color"), defaultColor),
			Option.bool(section, HudFrame.key(prefix, "Shadow"), defaultShadow),
			Option.bool(section, HudFrame.key(prefix, "Chroma"), false),
			HudRainbow.of(section, prefix));
	}

	public List<Option<?>> options() {
		List<Option<?>> options = new ArrayList<>(List.of(color, shadow, chroma));
		options.addAll(rainbow.options());
		return List.copyOf(options);
	}

	/** The same rows on every element, so each is translated once. */
	private static final String KEY = "setting.hudText.";

	public List<Setting> settings() {
		List<Setting> settings = new ArrayList<>(List.of(
			Setting.of(color, "Color del texto").withLabelKey(KEY + "color"),
			Setting.of(shadow, "Sombra del texto").withLabelKey(KEY + "shadow"),
			Setting.of(chroma, "Arcoíris").withLabelKey(KEY + "chroma")));
		settings.addAll(rainbow.settings(chroma));
		return List.copyOf(settings);
	}

	public boolean isRainbow() {
		return ClientConfig.get(chroma);
	}

	/** The colour of the style right now at the left of the first line. */
	public int color() {
		return colorAt(0, 0);
	}

	/** The colour of the style right now at a place of the element, for what is not drawn through here. */
	public int colorAt(int x, int y) {
		return ClientConfig.get(chroma)
			? rainbow.look().color(System.currentTimeMillis(), x, y / LINE_HEIGHT)
			: ClientConfig.get(color);
	}

	public boolean shadow() {
		return ClientConfig.get(shadow);
	}

	public int width(Font text, List<String> lines) {
		int widest = 0;
		for (String line : lines) {
			widest = Math.max(widest, text.width(line));
		}
		return widest;
	}

	public int height(List<String> lines) {
		return lines.size() * LINE_HEIGHT - 1;
	}

	/** The lines from (0, 0), left or right aligned within {@code width}. */
	public void draw(GuiGraphicsExtractor graphics, Font text, List<String> lines, int width, boolean alignRight) {
		draw(graphics, text, lines, width, alignRight, STYLED);
	}

	/** The same in a colour of the element's own, such as a warning. */
	public void draw(GuiGraphicsExtractor graphics, Font text, List<String> lines, int width, boolean alignRight,
			int rgb) {
		int y = 0;
		for (String line : lines) {
			int x = alignRight ? width - text.width(line) : 0;
			drawText(graphics, text, line, x, y, rgb);
			y += LINE_HEIGHT;
		}
	}

	/** One piece of text at a place of the element, in {@code rgb} or, with {@link #STYLED}, in the style's own. */
	public void drawText(GuiGraphicsExtractor graphics, Font text, String line, int x, int y, int rgb) {
		if (rgb == STYLED && isRainbow()) {
			RainbowLook look = rainbow.look();
			// Text with colour codes keeps them, so it is drawn whole.
			if (look.variesAlongALine() && line.indexOf(FORMAT_CODE) < 0) {
				drawLetters(graphics, text, line, x, y, look);
				return;
			}
		}
		graphics.text(text, line, x, y, OPAQUE | (rgb == STYLED ? colorAt(x, y) : rgb), shadow());
	}

	private void drawLetters(GuiGraphicsExtractor graphics, Font text, String line, int x, int y,
			RainbowLook look) {
		long now = System.currentTimeMillis();
		boolean isShadowed = shadow();
		int row = y / LINE_HEIGHT;
		int cursor = x;
		for (int i = 0; i < line.length(); i++) {
			String letter = letter(line.charAt(i));
			graphics.text(text, letter, cursor, y, OPAQUE | look.color(now, cursor, row), isShadowed);
			cursor += text.width(letter);
		}
	}

	private static String letter(char character) {
		if (character >= CACHED_LETTERS) {
			return String.valueOf(character);
		}
		if (LETTERS[character] == null) {
			LETTERS[character] = String.valueOf(character);
		}
		return LETTERS[character];
	}
}
