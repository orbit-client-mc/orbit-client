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
import me.hazch.pvpclient.core.lang.ClientLang;
import me.hazch.pvpclient.core.module.Setting;
import me.hazch.pvpclient.network.LegacyNetworkTexts;
import me.hazch.pvpclient.network.NetworkOptions;
import me.hazch.pvpclient.network.NetworkTexts;
import me.hazch.pvpclient.network.interpolation.InterpolationSteps;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.PlayerInfo;
import net.minecraft.client.network.handler.ClientPlayNetworkHandler;

/**
 * Connection diagnostics HUD element, top-right by default and shown or hidden with F8 (see
 * {@link NetworkControls}). The real ping comes from {@link PingSampler}; the tab value is what the server reports
 * (Hypixel always says 1). The text is rebuilt twice a second, and at once when the language changes, so drawing it
 * costs no allocations in between.
 * Render thread only.
 */
public final class NetOverlay implements HudElement {

	/** Key of this element in the HUD layout. */
	public static final String KEY = "network.diagnostics";

	static final Option.Bool SHOW_PING = NetDiagOptions.DIAG_SHOW_PING;
	static final Option.Bool SHOW_JITTER = NetDiagOptions.DIAG_SHOW_JITTER;
	static final Option.Bool SHOW_TPS = NetDiagOptions.DIAG_SHOW_TPS;
	static final Option.Bool SHOW_QUEUE = NetDiagOptions.DIAG_SHOW_QUEUE;
	static final Option.Bool SHOW_PACKETS = NetDiagOptions.DIAG_SHOW_PACKETS;
	static final Option.Bool SHOW_INTERPOLATION = Option.bool("network", "diagInterpolation", true);
	private static final HudFrame FRAME = HudFrame.of("network", "diag", false);
	private static final HudTextStyle STYLE = HudTextStyle.of("network", "diag", 0xFFFFFF);

	private static final long REFRESH_NANOS = TimeUnit.MILLISECONDS.toNanos(500);
	private static final double NANOS_PER_SECOND = TimeUnit.SECONDS.toNanos(1);
	private static final int MARGIN = 4;

	/** Replaced by the first {@link #update}, which always refreshes. */
	private List<String> lines = List.of("-");
	private int width;
	private long lastRefresh;
	private int builtRevision;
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
		if (lastRefresh == 0 || now - lastRefresh >= REFRESH_NANOS || builtRevision != ClientLang.revision()) {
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
		builtRevision = ClientLang.revision();

		DelayWindow queue = stats.queueDelay();
		List<String> built = new ArrayList<>(6);
		if (ClientConfig.get(SHOW_PING)) {
			built.add(NetworkTexts.PING.format(realPing(), tabPing(minecraft)));
		}
		if (ClientConfig.get(SHOW_JITTER)) {
			built.add(NetworkTexts.JITTER.format(format(stats.jitterMillis(), "%.1f ms")));
		}
		if (ClientConfig.get(SHOW_TPS)) {
			built.add(NetworkTexts.SERVER_TPS.format(format(stats.tps(), "%.1f")));
		}
		if (ClientConfig.get(SHOW_QUEUE)) {
			String median = format(queue.medianMillis(), "%.1f ms");
			built.add(NetworkTexts.QUEUE.format(median, format(queue.maxMillis(), "%.0f")));
		}
		if (ClientConfig.get(SHOW_PACKETS)) {
			built.add(NetworkTexts.PACKETS.format(format(perSecond, "%.0f/s")));
		}
		if (ClientConfig.get(SHOW_INTERPOLATION)) {
			built.add(LegacyNetworkTexts.INTERPOLATION.format(interpolation(stats)));
		}
		lines = built.isEmpty() ? List.of(NetworkTexts.NOTHING_SHOWN.get()) : List.copyOf(built);
	}

	private static String interpolation(NetStats stats) {
		if (!ClientConfig.get(NetworkOptions.REDUCED_INTERPOLATION)) {
			return LegacyNetworkTexts.TICKS_VANILLA.format(InterpolationSteps.VANILLA);
		}
		int steps = InterpolationSteps.forJitter(stats.jitterMillis());
		return steps == 1 ? LegacyNetworkTexts.ONE_TICK_ADAPTIVE.get() : LegacyNetworkTexts.TICKS_ADAPTIVE.format(steps);
	}

	private static String realPing() {
		double millis = PingSampler.medianMillis();
		if (Double.isNaN(millis)) {
			return PingSampler.failing() ? NetworkTexts.NO_RESPONSE.get() : NetworkTexts.MEASURING.get();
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
