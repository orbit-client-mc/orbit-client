package me.hazch.pvpclient.core.hud;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.Setting;

/**
 * The rainbow of one element: which settings it follows ({@link RainbowSync}) and its own, for when it follows
 * nobody else's. The settings of the groups and the global ones belong to no module: the client declares
 * {@link #sharedOptions()} once, and they are never part of an element's own options.
 */
public final class HudRainbow {

	public static final int MIN_SPEED = 1;
	public static final int MAX_SPEED = 10;
	/** One turn every six seconds. */
	public static final int DEFAULT_SPEED = 5;
	private static final String SHARED_SECTION = "rainbow";
	/** The rainbow rows are the same on every element and group, so each is translated once. */
	private static final String KEY = "setting.hudRainbow.";
	static final String SYNC_KEY = KEY + "sync";

	/** The three choices that make a look. */
	private record Choices(Option.Choice<RainbowStyle> style, Option.Choice<RainbowPalette> palette, Option.IntRange speed) {

		static Choices of(String section, String prefix) {
			return new Choices(
				Option.choice(section, HudKeys.key(prefix, "Style"), RainbowStyle.class, RainbowStyle.SOLID),
				Option.choice(section, HudKeys.key(prefix, "Palette"), RainbowPalette.class, RainbowPalette.FULL),
				Option.intRange(section, HudKeys.key(prefix, "Speed"), MIN_SPEED, MAX_SPEED, DEFAULT_SPEED));
		}

		List<Option<?>> options() {
			return List.of(style, palette, speed);
		}

		List<Setting> settings() {
			return List.of(
				Setting.of(style, "Estilo del arcoíris", RainbowStyle::label).withLabelKey(KEY + "style"),
				Setting.of(palette, "Gama de colores", RainbowPalette::label).withLabelKey(KEY + "palette"),
				Setting.of(speed, "Velocidad").withLabelKey(KEY + "speed"));
		}

		RainbowLook look() {
			return new RainbowLook(ClientConfig.get(style), ClientConfig.get(palette), ClientConfig.get(speed));
		}
	}

	private static final Map<RainbowSync, Choices> SHARED = shared();

	private final Option.Choice<RainbowSync> sync;
	private final Choices own;

	private HudRainbow(Option.Choice<RainbowSync> sync, Choices own) {
		this.sync = sync;
		this.own = own;
	}

	/** The rainbow of the element whose options are {@code <section>.<prefix>…}. */
	public static HudRainbow of(String section, String prefix) {
		Objects.requireNonNull(prefix, "prefix");
		String chroma = HudKeys.key(prefix, "Chroma");
		return new HudRainbow(
			Option.choice(section, chroma + "Sync", RainbowSync.class, RainbowSync.GLOBAL),
			Choices.of(section, chroma));
	}

	private static Map<RainbowSync, Choices> shared() {
		Map<RainbowSync, Choices> shared = new EnumMap<>(RainbowSync.class);
		shared.put(RainbowSync.GLOBAL, Choices.of(SHARED_SECTION, "global"));
		shared.put(RainbowSync.GROUP_A, Choices.of(SHARED_SECTION, "groupA"));
		shared.put(RainbowSync.GROUP_B, Choices.of(SHARED_SECTION, "groupB"));
		shared.put(RainbowSync.GROUP_C, Choices.of(SHARED_SECTION, "groupC"));
		return shared;
	}

	/** The options of the groups and the global ones. The client declares them, once. */
	public static List<Option<?>> sharedOptions() {
		List<Option<?>> options = new ArrayList<>();
		SHARED.values().forEach(choices -> options.addAll(choices.options()));
		return List.copyOf(options);
	}

	/** What changes the look of everything that follows {@code sync}; nothing for {@link RainbowSync#INDIVIDUAL}. */
	public static List<Setting> sharedSettings(RainbowSync sync) {
		Choices choices = SHARED.get(sync);
		return choices == null ? List.of() : choices.settings();
	}

	/** The element's options: whose settings it follows, and its own. */
	public List<Option<?>> options() {
		List<Option<?>> options = new ArrayList<>();
		options.add(sync);
		options.addAll(own.options());
		return List.copyOf(options);
	}

	/** Shown while the rainbow is on; the element's own choices only while it follows nobody else's. */
	public List<Setting> settings(Option.Bool on) {
		List<Setting> settings = new ArrayList<>();
		settings.add(Setting.of(sync, "Sincronizar", RainbowSync::label).withLabelKey(SYNC_KEY)
			.shownWhen(() -> ClientConfig.get(on)));
		own.settings().forEach(setting -> settings.add(setting.shownWhen(
			() -> ClientConfig.get(on) && ClientConfig.get(sync) == RainbowSync.INDIVIDUAL)));
		return List.copyOf(settings);
	}

	public RainbowSync sync() {
		return ClientConfig.get(sync);
	}

	/** The look in force: the element's own, its group's or the global one. */
	public RainbowLook look() {
		Choices choices = SHARED.get(sync());
		return choices == null ? own.look() : choices.look();
	}
}
