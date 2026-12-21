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
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Java heap in use. It rises and falls as the garbage collector runs; that is normal. */
public final class MemoryElement implements HudElement {

	static final Option.Choice<MemoryText.Format> FORMAT = HudElementOptions.MEMORY_FORMAT;
	static final Option.Bool WARNING_COLOR = HudElementOptions.MEMORY_WARNING_COLOR;
	private static final HudFrame FRAME = HudFrame.of("hud", "memory", false);
	private static final HudTextStyle STYLE = HudTextStyle.of("hud", "memory", 0xFFFFFF);
	private static final int MARGIN = 4;
	private static final int DEFAULT_Y = 40;
	private static final long REFRESH_NANOS = 500_000_000L;

	private List<String> lines = List.of("");
	private int width;
	private long refreshedAt;
	private MemoryText.Format shownFormat;
	private long usedBytes;
	private long maxBytes;

	public static List<Option<?>> options() {
		List<Option<?>> options = new ArrayList<>(FRAME.options());
		options.addAll(STYLE.options());
		options.add(FORMAT);
		options.add(WARNING_COLOR);
		return List.copyOf(options);
	}

	@Override
	public String id() {
		return "memory";
	}

	@Override
	public String name() {
		return "Memoria";
	}

	@Override
	public String description() {
		return "Memoria de Java en uso.";
	}

	@Override
	public HudPlacement defaultPlacement() {
		return new HudPlacement(false, HudAnchor.TOP_LEFT, MARGIN, DEFAULT_Y, 1.0F);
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
			Setting.of(FORMAT, "Formato", format -> format == MemoryText.Format.AMOUNT ? "812/2048 MB" : "40 %"),
			Setting.of(WARNING_COLOR, "Aviso si está casi llena"));
	}

	@Override
	public void update(Minecraft minecraft, boolean preview) {
		long now = System.nanoTime();
		MemoryText.Format format = ClientConfig.get(FORMAT);
		if (shownFormat == null || format != shownFormat || now - refreshedAt >= REFRESH_NANOS) {
			shownFormat = format;
			refreshedAt = now;
			Runtime runtime = Runtime.getRuntime();
			usedBytes = runtime.totalMemory() - runtime.freeMemory();
			maxBytes = runtime.maxMemory();
			lines = List.of(MemoryText.of(usedBytes, maxBytes, format));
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
		if (ClientConfig.get(WARNING_COLOR)) {
			color = Warnings.memory(usedBytes, maxBytes, color);
		}
		STYLE.draw(graphics, minecraft.font, lines, width, alignRight, color);
	}
}
