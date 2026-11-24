package me.hazch.pvpclient.hud.element;

import java.util.ArrayList;
import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudAnchor;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.hud.HudPlacement;
import me.hazch.pvpclient.core.hud.HudTextStyle;
import me.hazch.pvpclient.core.module.Setting;
import me.hazch.pvpclient.hud.fps.FpsLabel;
import net.minecraft.client.Minecraft;

/** Frames per second, top-left by default. */
public final class FpsElement implements HudElement {

	static final Option.Choice<FpsLabel.Format> FORMAT = Option.choice("hud", "fpsFormat", FpsLabel.Format.class,
		FpsLabel.Format.SUFFIX);
	private static final HudTextStyle STYLE = HudTextStyle.of("hud", "fps", 0xFFFFFF, false);
	private static final int MARGIN = 4;

	private final FpsLabel label = new FpsLabel();
	private List<String> lines = List.of("");
	private int width;

	public static List<Option<?>> options() {
		List<Option<?>> options = new ArrayList<>(STYLE.options());
		options.add(FORMAT);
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
		return "FPS actuales.";
	}

	@Override
	public HudPlacement defaultPlacement() {
		return HudPlacement.at(HudAnchor.TOP_LEFT, MARGIN, MARGIN);
	}

	@Override
	public List<Setting> settings() {
		List<Setting> settings = new ArrayList<>();
		settings.add(Setting.of(FORMAT, "Formato", format -> switch (format) {
			case SUFFIX -> "144 FPS";
			case PREFIX -> "FPS: 144";
			case NUMBER -> "144";
		}));
		settings.addAll(STYLE.settings());
		return List.copyOf(settings);
	}

	@Override
	public void update(Minecraft minecraft, boolean preview) {
		String text = label.text(Minecraft.getCurrentFps(), ClientConfig.get(FORMAT));
		if (text != lines.get(0)) {
			lines = List.of(text);
		}
		width = STYLE.width(minecraft.textRenderer, lines);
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
	public void render(Minecraft minecraft, boolean alignRight) {
		STYLE.draw(minecraft.textRenderer, lines, width, alignRight);
	}
}
