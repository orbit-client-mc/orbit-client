package me.hazch.pvpclient.network.diag;

import java.util.Locale;
import java.util.concurrent.TimeUnit;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.network.NetworkOptions;
import me.hazch.pvpclient.network.interpolation.InterpolationSteps;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.PlayerInfo;
import net.minecraft.client.network.handler.ClientPlayNetworkHandler;
import net.minecraft.client.render.Window;
import net.minecraft.client.render.TextRenderer;

/**
 * Connection diagnostics in the top-right corner (toggled with F8, see {@link NetworkControls}). The real ping
 * comes from {@link PingSampler}; the tab value is what the server reports (Hypixel always says 1). The text is
 * rebuilt twice a second, so drawing it costs no allocations in between. Render thread only.
 */
public final class NetOverlay {

	private static final long REFRESH_NANOS = TimeUnit.MILLISECONDS.toNanos(500);
	private static final double NANOS_PER_SECOND = TimeUnit.SECONDS.toNanos(1);
	private static final int MARGIN = 4;
	private static final int LINE_HEIGHT = 10;
	private static final int WHITE = 0xFFFFFF;

	private static boolean visible;
	private static String[] lines = new String[0];
	private static int[] widths = new int[0];
	private static int screenWidth;
	private static long lastRefresh;
	private static long lastPackets;

	private NetOverlay() {
	}

	public static boolean toggle() {
		visible = !visible;
		lastRefresh = 0;
		return visible;
	}

	public static boolean isVisible() {
		return visible;
	}

	public static void render(Minecraft minecraft) {
		if (!visible || minecraft.options.debugEnabled) {
			return;
		}
		long now = System.nanoTime();
		if (lastRefresh == 0 || now - lastRefresh >= REFRESH_NANOS) {
			refresh(minecraft, now);
		}
		TextRenderer text = minecraft.textRenderer;
		for (int i = 0; i < lines.length; i++) {
			text.drawWithShadow(lines[i], screenWidth - MARGIN - widths[i], MARGIN + i * LINE_HEIGHT, WHITE);
		}
	}

	private static void refresh(Minecraft minecraft, long now) {
		NetStats stats = NetStats.INSTANCE;
		long packets = stats.packets();
		double perSecond = lastRefresh == 0 ? Double.NaN : (packets - lastPackets) / ((now - lastRefresh) / NANOS_PER_SECOND);
		lastPackets = packets;
		lastRefresh = now;

		DelayWindow queue = stats.queueDelay();
		lines = new String[] {
			"Ping " + realPing() + " (tab " + tabPing(minecraft) + ")",
			"Jitter " + format(stats.jitterMillis(), "%.1f ms"),
			"TPS servidor " + format(stats.tps(), "%.1f"),
			"Cola " + format(queue.medianMillis(), "%.1f ms") + " (máx " + format(queue.maxMillis(), "%.0f") + ")",
			"Paquetes " + format(perSecond, "%.0f/s"),
			"Interpolación " + interpolation(stats),
		};
		TextRenderer text = minecraft.textRenderer;
		widths = new int[lines.length];
		for (int i = 0; i < lines.length; i++) {
			widths[i] = text.getWidth(lines[i]);
		}
		screenWidth = new Window(minecraft).getWidth();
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

	private static String tabPing(Minecraft minecraft) {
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
