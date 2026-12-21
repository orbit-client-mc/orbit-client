package me.hazch.pvpclient.hud.element;

import java.util.ArrayList;
import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudAnchor;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.hud.HudFrame;
import me.hazch.pvpclient.core.hud.HudPlacement;
import me.hazch.pvpclient.core.hud.HudTextStyle;
import me.hazch.pvpclient.core.module.Setting;
import me.hazch.pvpclient.hud.fps.FpsLabel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Frames per second, top-left by default. */
public final class FpsElement implements HudElement {

	static final Option.Choice<FpsLabel.Format> FORMAT = HudElementOptions.FPS_FORMAT;
	static final Option.Bool WARNING_COLORS = HudElementOptions.FPS_WARNING_COLORS;
	private static final HudFrame FRAME = HudFrame.of("hud", "fps", false);
	private static final HudTextStyle STYLE = HudTextStyle.of("hud", "fps", 0xFFFFFF);
	private static final int MARGIN = 4;

	private final FpsLabel label = new FpsLabel();
	private List<String> lines = List.of("");
	private int width;

	public static List<Option<?>> options() {
		List<Option<?>> options = new ArrayList<>(FRAME.options());
		options.addAll(STYLE.options());
		options.add(FORMAT);
		options.add(WARNING_COLORS);
		return List.copyOf(options);
	}

	@Override
	public String id() {
		return "fps";
	}

	@Override
	public String name() {
		return "Contador de FPS";
	}

	@Override
	public String description() {
		return "Los FPS a los que va el juego ahora mismo.";
	}

	@Override
	public HudPlacement defaultPlacement() {
		return HudPlacement.at(HudAnchor.TOP_LEFT, MARGIN, MARGIN);
	}

	@Override
	public HudFrame frame() {
		return FRAME;
	}

	@Override
	public List<Setting> generalSettings() {
		return FRAME.settingsWith(STYLE);
	}

	@Override
	public List<Setting> settings() {
		return List.of(
			Setting.of(FORMAT, "Formato", format -> switch (format) {
				case SUFFIX -> "144 FPS";
				case PREFIX -> "FPS: 144";
				case NUMBER -> "144";
			}),
			Setting.of(WARNING_COLORS, "Color de aviso si bajan"));
	}

	@Override
	public void update(Minecraft minecraft, boolean preview) {
		String text = label.text(minecraft.getFps(), ClientConfig.get(FORMAT));
		if (text != lines.get(0)) {
			lines = List.of(text);
		}
		width = STYLE.width(minecraft.font, lines);
	}

	@Override
	public int width() {
		return width;
	}

	@Override
	public int height() {
		return STYLE.height(lines);
	}

	@Override
	public void render(Minecraft minecraft, GuiGraphicsExtractor graphics, boolean alignRight) {
		int color = HudTextStyle.STYLED;
		if (ClientConfig.get(WARNING_COLORS)) {
			color = Warnings.fps(minecraft.getFps(), color);
		}
		STYLE.draw(graphics, minecraft.font, lines, width, alignRight, color);
	}
}
