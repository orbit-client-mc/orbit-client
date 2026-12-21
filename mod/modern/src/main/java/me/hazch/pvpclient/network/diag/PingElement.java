package me.hazch.pvpclient.network.diag;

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

/**
 * The ping on its own: the measured round trip (see {@link PingSampler}), or what the server's player list says
 * while there is no measurement yet.
 */
public final class PingElement implements HudElement {

	static final String KEY = "network.ping";
	static final Option.Bool LATENCY_COLORS = NetDiagOptions.PING_LATENCY_COLORS;
	private static final HudFrame FRAME = HudFrame.of("network", "ping", false);
	private static final HudTextStyle STYLE = HudTextStyle.of("network", "ping", 0xFFFFFF);
	private static final int MARGIN = 4;
	private static final int DEFAULT_Y = 52;
	private static final long REFRESH_NANOS = 500_000_000L;

	private List<String> lines = List.of("Ping -");
	private int width;
	private long refreshedAt;
	private boolean refreshed;
	private double millis = Double.NaN;

	public static List<Option<?>> options() {
		List<Option<?>> options = new ArrayList<>(FRAME.options());
		options.addAll(STYLE.options());
		options.add(LATENCY_COLORS);
		return List.copyOf(options);
	}

	@Override
	public String id() {
		return "ping";
	}

	@Override
	public String name() {
		return "Ping";
	}

	@Override
	public String description() {
		return "Tu ping con el servidor.";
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
		return List.of(Setting.of(LATENCY_COLORS, "Color según la latencia"));
	}

	@Override
	public void update(Minecraft minecraft, boolean preview) {
		long now = System.nanoTime();
		if (!refreshed || now - refreshedAt >= REFRESH_NANOS) {
			refreshed = true;
			refreshedAt = now;
			double measured = PingSampler.medianMillis();
			String tabPing = NetOverlay.tabPing(minecraft);
			millis = PingText.millis(measured, tabPing);
			String text = PingText.of(measured, tabPing);
			if (!text.equals(lines.get(0))) {
				lines = List.of(text);
			}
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
		if (ClientConfig.get(LATENCY_COLORS)) {
			color = PingText.color(millis, color);
		}
		STYLE.draw(graphics, minecraft.font, lines, width, alignRight, color);
	}
}
