package me.hazch.pvpclient.hud.element;

import java.time.LocalDate;
import java.time.LocalTime;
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

/** The computer's time. */
public final class ClockElement implements HudElement {

	static final Option.Choice<ClockText.Format> FORMAT = Option.choice("hud", "clockFormat", ClockText.Format.class,
		ClockText.Format.H24);
	static final Option.Bool SECONDS = Option.bool("hud", "clockSeconds", false);
	static final Option.Bool DATE = Option.bool("hud", "clockDate", false);
	private static final HudFrame FRAME = HudFrame.of("hud", "clock", false);
	private static final HudTextStyle STYLE = HudTextStyle.of("hud", "clock", 0xFFFFFF);
	private static final int MARGIN = 4;
	private static final int DEFAULT_Y = 28;
	private static final long MILLIS_PER_SECOND = 1000;

	private List<String> lines = List.of("");
	private int width;
	private long shownSecond = -1;
	private ClockText.Format shownFormat;
	private boolean shownSeconds;
	private boolean shownDate;

	public static List<Option<?>> options() {
		List<Option<?>> options = new ArrayList<>(FRAME.options());
		options.addAll(STYLE.options());
		options.add(FORMAT);
		options.add(SECONDS);
		options.add(DATE);
		return List.copyOf(options);
	}

	@Override
	public String id() {
		return "clock";
	}

	@Override
	public String name() {
		return "Reloj";
	}

	@Override
	public String description() {
		return "La hora de tu ordenador.";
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
			Setting.of(FORMAT, "Formato", format -> format == ClockText.Format.H24 ? "24 horas" : "12 horas"),
			Setting.of(SECONDS, "Segundos"),
			Setting.of(DATE, "Fecha"));
	}

	/** The text is rebuilt once a second or when a setting changes, not every frame. */
	@Override
	public void update(Minecraft minecraft, boolean preview) {
		long second = System.currentTimeMillis() / MILLIS_PER_SECOND;
		ClockText.Format format = ClientConfig.get(FORMAT);
		boolean seconds = ClientConfig.get(SECONDS);
		boolean date = ClientConfig.get(DATE);
		if (second != shownSecond || format != shownFormat || seconds != shownSeconds || date != shownDate) {
			shownSecond = second;
			shownFormat = format;
			shownSeconds = seconds;
			shownDate = date;
			String time = ClockText.of(LocalTime.now(), format, seconds);
			lines = date ? List.of(time, ClockText.date(LocalDate.now())) : List.of(time);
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
