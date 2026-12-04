package me.hazch.pvpclient.network.diag;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudAnchor;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.hud.HudFrame;
import me.hazch.pvpclient.core.hud.HudPlacement;
import me.hazch.pvpclient.core.hud.HudTextStyle;
import me.hazch.pvpclient.core.module.Setting;
import me.hazch.pvpclient.network.NetworkOptions;
import me.hazch.pvpclient.network.interpolation.InterpolationSteps;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.PlayerInfo;
import net.minecraft.client.network.handler.ClientPlayNetworkHandler;

/**
 * Connection diagnostics HUD element, top-right by default and shown or hidden with F8 (see
 * {@link NetworkControls}). The real ping comes from {@link PingSampler}; the tab value is what the server reports
 * (Hypixel always says 1). The text is rebuilt twice a second, so drawing it costs no allocations in between.
 * Render thread only.
 */
public final class NetOverlay implements HudElement {

	/** Key of this element in the HUD layout. */
	public static final String KEY = "network.diagnostics";

	static final Option.Bool SHOW_PING = Option.bool("network", "diagPing", true);
	static final Option.Bool SHOW_JITTER = Option.bool("network", "diagJitter", true);
	static final Option.Bool SHOW_TPS = Option.bool("network", "diagTps", true);
	static final Option.Bool SHOW_QUEUE = Option.bool("network", "diagQueue", true);
	static final Option.Bool SHOW_PACKETS = Option.bool("network", "diagPackets", true);
	static final Option.Bool SHOW_INTERPOLATION = Option.bool("network", "diagInterpolation", true);
	private static final HudFrame FRAME = HudFrame.of("network", "diag", false);
	private static final HudTextStyle STYLE = HudTextStyle.of("network", "diag", 0xFFFFFF);

	private static final long REFRESH_NANOS = TimeUnit.MILLISECONDS.toNanos(500);
	private static final double NANOS_PER_SECOND = TimeUnit.SECONDS.toNanos(1);
	private static final int MARGIN = 4;

	private List<String> lines = List.of("Ping midiendo...");
	private int width;
	private long lastRefresh;
	private long lastPackets;

	public static List<Option<?>> options() {
		List<Option<?>> options = new ArrayList<>(List.of(SHOW_PING, SHOW_JITTER, SHOW_TPS, SHOW_QUEUE, SHOW_PACKETS,
			SHOW_INTERPOLATION));
		options.addAll(FRAME.options());
		options.addAll(STYLE.options());
		return List.copyOf(options);
	}

	@Override
	public String id() {
		return "diagnostics";
	}

	@Override
	public String name() {
		return "Diagnóstico de red";
	}

	@Override
	public String description() {
		return "Ping real, jitter, TPS del servidor y cola de paquetes.";
	}

	@Override
	public HudPlacement defaultPlacement() {
		return new HudPlacement(false, HudAnchor.TOP_RIGHT, -MARGIN, MARGIN, 1.0F);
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
			Setting.of(SHOW_PING, "Ping"),
			Setting.of(SHOW_JITTER, "Jitter"),
			Setting.of(SHOW_TPS, "TPS del servidor"),
			Setting.of(SHOW_QUEUE, "Cola de paquetes"),
			Setting.of(SHOW_PACKETS, "Paquetes por segundo"),
			Setting.of(SHOW_INTERPOLATION, "Interpolación"));
	}

	@Override
	public void update(Minecraft minecraft, boolean preview) {
		long now = System.nanoTime();
		if (lastRefresh == 0 || now - lastRefresh >= REFRESH_NANOS) {
			refresh(minecraft, now);
			width = STYLE.width(minecraft.textRenderer, lines);
		}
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

	private void refresh(Minecraft minecraft, long now) {
		NetStats stats = NetStats.INSTANCE;
		long packets = stats.packets();
		double perSecond = lastRefresh == 0 ? Double.NaN : (packets - lastPackets) / ((now - lastRefresh) / NANOS_PER_SECOND);
		lastPackets = packets;
		lastRefresh = now;

		DelayWindow queue = stats.queueDelay();
		List<String> built = new ArrayList<>(6);
		if (ClientConfig.get(SHOW_PING)) {
			built.add("Ping " + realPing() + " (tab " + tabPing(minecraft) + ")");
		}
		if (ClientConfig.get(SHOW_JITTER)) {
			built.add("Jitter " + format(stats.jitterMillis(), "%.1f ms"));
		}
		if (ClientConfig.get(SHOW_TPS)) {
			built.add("TPS servidor " + format(stats.tps(), "%.1f"));
		}
		if (ClientConfig.get(SHOW_QUEUE)) {
			built.add("Cola " + format(queue.medianMillis(), "%.1f ms") + " (máx " + format(queue.maxMillis(), "%.0f") + ")");
		}
		if (ClientConfig.get(SHOW_PACKETS)) {
			built.add("Paquetes " + format(perSecond, "%.0f/s"));
		}
		if (ClientConfig.get(SHOW_INTERPOLATION)) {
			built.add("Interpolación " + interpolation(stats));
		}
		lines = built.isEmpty() ? List.of("Red") : List.copyOf(built);
	}

	private static String interpolation(NetStats stats) {
		if (!ClientConfig.get(NetworkOptions.REDUCED_INTERPOLATION)) {
			return InterpolationSteps.VANILLA + " ticks (vanilla)";
		}
		int steps = InterpolationSteps.forJitter(stats.jitterMillis());
		return steps + (steps == 1 ? " tick" : " ticks") + " (adaptativa)";
	}

	private static String realPing() {
		double millis = PingSampler.medianMillis();
		if (Double.isNaN(millis)) {
			return PingSampler.failing() ? "sin respuesta" : "midiendo...";
		}
		return String.format(Locale.ROOT, "%.0f ms", millis);
	}

	static String tabPing(Minecraft minecraft) {
		ClientPlayNetworkHandler handler = minecraft.getNetworkHandler();
		if (handler == null || minecraft.player == null) {
			return "-";
		}
		PlayerInfo self = handler.getOnlinePlayer(minecraft.player.getUuid());
		return self == null ? "-" : String.valueOf(self.getPing());
	}

	private static String format(double value, String pattern) {
		return Double.isNaN(value) ? "-" : String.format(Locale.ROOT, pattern, value);
	}
}
