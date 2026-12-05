package me.hazch.pvpclient.core.hud;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.Setting;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The box a HUD element can have behind its content: a background and a one-pixel outline, with the space around
 * the content. {@link HudRenderer} draws it, so every element that declares one gets the same options. Its options
 * live under {@code <section>.<prefix>…} in {@code pvpclient.json}; the owning module lists {@link #options()}.
 */
public final class HudFrame {

	public static final int DEFAULT_PADDING = 2;
	public static final int MAX_PADDING = 8;
	/** No box and nothing to configure. */
	public static final HudFrame NONE = new HudFrame(null);

	private static final int DEFAULT_OPACITY = 40;
	private static final int PERCENT = 100;
	private static final int ALPHA_MAX = 255;
	private static final int ALPHA_SHIFT = 24;
	private static final int RGB_MASK = 0xFFFFFF;
	private static final int LINE = 1;

	private record Options(Option.Bool background, Option.Rgb backgroundColor, Option.IntRange backgroundOpacity,
			Option.IntRange padding, Option.Bool border, Option.Rgb borderColor) {
	}

	private final Options options;

	private HudFrame(Options options) {
		this.options = options;
	}

	public static HudFrame of(String section, String prefix, boolean defaultBackground) {
		return of(section, prefix, defaultBackground, DEFAULT_OPACITY, DEFAULT_PADDING);
	}

	public static HudFrame of(String section, String prefix, boolean defaultBackground, int defaultOpacity,
			int defaultPadding) {
		Objects.requireNonNull(prefix, "prefix");
		return new HudFrame(new Options(
			Option.bool(section, key(prefix, "Background"), defaultBackground),
			Option.rgb(section, key(prefix, "BackgroundColor"), 0x000000),
			Option.intRange(section, key(prefix, "BackgroundOpacity"), 0, PERCENT, defaultOpacity),
			Option.intRange(section, key(prefix, "Padding"), 0, MAX_PADDING, defaultPadding),
			Option.bool(section, key(prefix, "Border"), false),
			Option.rgb(section, key(prefix, "BorderColor"), RGB_MASK)));
	}

	/** {@code prefix + suffix}, or the suffix alone, in camel case, when there is no prefix. */
	static String key(String prefix, String suffix) {
		return prefix.isEmpty() ? Character.toLowerCase(suffix.charAt(0)) + suffix.substring(1) : prefix + suffix;
	}

	public List<Option<?>> options() {
		return options == null ? List.of() : List.of(options.background(), options.backgroundColor(),
			options.backgroundOpacity(), options.padding(), options.border(), options.borderColor());
	}

	/** The same rows on every element, so each is translated once. */
	private static final String KEY = "setting.hudFrame.";

	public List<Setting> settings() {
		return options == null ? List.of() : List.of(
			Setting.of(options.background(), "Fondo").withLabelKey(KEY + "background"),
			Setting.of(options.backgroundColor(), "Color del fondo").withLabelKey(KEY + "backgroundColor"),
			Setting.of(options.backgroundOpacity(), "Opacidad del fondo", "%").withLabelKey(KEY + "backgroundOpacity"),
			Setting.of(options.padding(), "Margen interior", "px").withLabelKey(KEY + "padding"),
			Setting.of(options.border(), "Borde").withLabelKey(KEY + "border"),
			Setting.of(options.borderColor(), "Color del borde").withLabelKey(KEY + "borderColor"));
	}

	/** The box's settings followed by the text's: what an element offers as its general settings. */
	public List<Setting> settingsWith(HudTextStyle text) {
		List<Setting> all = new ArrayList<>(settings());
		all.addAll(text.settings());
		return List.copyOf(all);
	}

	/** Space between the edge of the box and the content on each side, in GUI pixels. */
	public int inset() {
		return options == null ? 0
			: inset(ClientConfig.get(options.background()), ClientConfig.get(options.border()),
				ClientConfig.get(options.padding()));
	}

	static int inset(boolean background, boolean border, int padding) {
		if (!background && !border) {
			return 0;
		}
		return padding + (border ? LINE : 0);
	}

	static int argb(int opacityPercent, int rgb) {
		return opacityPercent * ALPHA_MAX / PERCENT << ALPHA_SHIFT | rgb & RGB_MASK;
	}

	/** Whether a background shows, for content that shades part of it. */
	public boolean hasBackground() {
		return options != null && ClientConfig.get(options.background())
			&& ClientConfig.get(options.backgroundOpacity()) > 0;
	}

	/** Space between the content and the box's outline: how far such shading may reach past the content. */
	public int padding() {
		return inset() == 0 ? 0 : ClientConfig.get(options.padding());
	}

	/** Draws the box from (0, 0); {@code width} and {@code height} include the inset. */
	void draw(GuiGraphicsExtractor graphics, int width, int height) {
		if (options == null) {
			return;
		}
		if (ClientConfig.get(options.background())) {
			int opacity = ClientConfig.get(options.backgroundOpacity());
			if (opacity > 0) {
				graphics.fill(0, 0, width, height, argb(opacity, ClientConfig.get(options.backgroundColor())));
			}
		}
		if (ClientConfig.get(options.border())) {
			int color = argb(PERCENT, ClientConfig.get(options.borderColor()));
			graphics.fill(0, 0, width, LINE, color);
			graphics.fill(0, height - LINE, width, height, color);
			graphics.fill(0, LINE, LINE, height - LINE, color);
			graphics.fill(width - LINE, LINE, width, height - LINE, color);
		}
	}
}
