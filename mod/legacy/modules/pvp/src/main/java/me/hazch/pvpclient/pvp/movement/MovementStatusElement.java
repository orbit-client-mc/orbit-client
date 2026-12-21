package me.hazch.pvpclient.pvp.movement;

import java.util.ArrayList;
import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudAnchor;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.hud.HudFrame;
import me.hazch.pvpclient.core.hud.HudPlacement;
import me.hazch.pvpclient.core.hud.HudTextStyle;
import me.hazch.pvpclient.core.lang.ClientLang;
import me.hazch.pvpclient.core.module.Setting;
import me.hazch.pvpclient.pvp.PvpTexts;
import net.minecraft.client.Minecraft;

/** Says when sprint or sneak is on without holding its key; empty when neither is. */
public final class MovementStatusElement implements HudElement {

	static final Option.Bool BRACKETS = MovementStatusOptions.BRACKETS;
	private static final HudFrame FRAME = HudFrame.of("pvp", "movementStatus", false);
	private static final HudTextStyle STYLE = HudTextStyle.of("pvp", "movementStatus", 0xFFFFFF);
	private static final int MARGIN = 4;
	private static final List<String> NONE = List.of();

	private MovementStatusLines plain;
	private MovementStatusLines inBrackets;
	/** The language revision {@link #plain} and {@link #inBrackets} were made for; none yet. */
	private int textsRevision = -1;
	private List<String> lines = NONE;
	private int width;

	public static List<Option<?>> options() {
		List<Option<?>> options = new ArrayList<>(FRAME.options());
		options.addAll(STYLE.options());
		options.add(BRACKETS);
		return List.copyOf(options);
	}

	@Override
	public String id() {
		return "movementStatus";
	}

	@Override
	public String name() {
		return "Estado de movimiento";
	}

	@Override
	public String description() {
		return "Avisa cuando corres o te agachas sin mantener la tecla.";
	}

	@Override
	public HudPlacement defaultPlacement() {
		return HudPlacement.at(HudAnchor.BOTTOM_LEFT, MARGIN, -MARGIN);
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
		return List.of(Setting.of(BRACKETS, "Entre corchetes"));
	}

	@Override
	public void update(Minecraft minecraft, boolean preview) {
		if (textsRevision != ClientLang.revision()) {
			textsRevision = ClientLang.revision();
			String sprint = PvpTexts.SPRINT_LATCHED.get();
			String always = PvpTexts.SPRINT_ALWAYS.get();
			String sneak = PvpTexts.SNEAK_LATCHED.get();
			plain = MovementStatusLines.of(sprint, always, sneak);
			inBrackets = MovementStatusLines.inBrackets(sprint, always, sneak);
		}
		MovementStatusLines texts = ClientConfig.get(BRACKETS) ? inBrackets : plain;
		List<String> showing = texts.showing(ToggleMovement.sprintAlways(), ToggleMovement.sprintLatched(),
			ToggleMovement.sneakLatched());
		lines = showing.isEmpty() && preview ? texts.both() : showing;
		width = lines.isEmpty() ? 0 : STYLE.width(minecraft.textRenderer, lines);
	}

	@Override
	public int width() {
		return width;
	}

	@Override
	public int height() {
		return lines.isEmpty() ? 0 : STYLE.height(lines);
	}

	@Override
	public void render(Minecraft minecraft, boolean alignRight) {
		if (!lines.isEmpty()) {
			STYLE.draw(minecraft.textRenderer, lines, width, alignRight);
		}
	}
}
