package me.hazch.pvpclient.gui.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.ClientHud;
import me.hazch.pvpclient.core.hud.HudPlacement;
import me.hazch.pvpclient.core.hud.HudRainbow;
import me.hazch.pvpclient.core.hud.ModuleHudElement;
import me.hazch.pvpclient.core.hud.RainbowSync;
import me.hazch.pvpclient.core.module.Setting;
import me.hazch.pvpclient.gui.GuiTexts;

/** The settings sheet of a HUD element, the same from its card and in the HUD editor. */
final class ElementSettings {

	private static final float SCALE_ROUNDING = 20.0F;

	private ElementSettings() {
	}

	/** Size and shared look first, then what only this element has. */
	static List<SheetRow> rows(ModuleHudElement element) {
		float range = HudPlacement.MAX_SCALE - HudPlacement.MIN_SCALE;
		float scale = ClientHud.placement(element).scale();
		SheetRow.Slider size = new SheetRow.Slider(GuiTexts.SIZE.get(), times(scale), times(HudPlacement.MAX_SCALE),
			(scale - HudPlacement.MIN_SCALE) / range,
			fraction -> rescale(element, (float) (HudPlacement.MIN_SCALE + fraction * range)));
		List<Setting> general = element.element().generalSettings();
		List<Setting> shared = new ArrayList<>(general);
		String note = "";
		Optional<RainbowSync> sync = rainbowSync(general);
		if (sync.isPresent()) {
			// The settings of a group or the global ones belong to no element, so they are added here.
			shared.addAll(HudRainbow.sharedSettings(sync.get()));
			note = RainbowNote.of(sync.get(), namesFollowing(sync.get(), element));
		}
		return SheetRow.forElement(element.name(), size, shared, note, element.element().settings());
	}

	/** Whose rainbow settings the element follows; empty while its rainbow is off or when it has none. */
	private static Optional<RainbowSync> rainbowSync(List<Setting> general) {
		for (Setting setting : general) {
			if (setting.option() instanceof Option.Choice<?> choice && choice.type() == RainbowSync.class
					&& setting.isShown()) {
				return Optional.of((RainbowSync) ClientConfig.get(choice));
			}
		}
		return Optional.empty();
	}

	private static List<String> namesFollowing(RainbowSync sync, ModuleHudElement except) {
		return ClientHud.elements().stream()
			.filter(other -> !other.key().equals(except.key()))
			.filter(other -> rainbowSync(other.element().generalSettings()).filter(sync::equals).isPresent())
			.map(ModuleHudElement::name)
			.toList();
	}

	/** In memory, in steps of 0.05; {@link ClientHud#save} writes it. */
	static void rescale(ModuleHudElement element, float scale) {
		float rounded = Math.round(scale * SCALE_ROUNDING) / SCALE_ROUNDING;
		ClientHud.setPlacement(element, ClientHud.placement(element).withScale(rounded));
	}

	/**
	 * Every setting of the element back to its default; where it is and whether it shows stay. The settings of the
	 * groups and the global ones reach other elements, so they are left as they are.
	 */
	static void resetLook(ModuleHudElement element) {
		SettingsForm.reset(element.element().generalSettings());
		SettingsForm.reset(element.element().settings());
		rescale(element, element.element().defaultPlacement().scale());
	}

	private static String times(float scale) {
		return String.format(Locale.ROOT, "%.2f×", scale);
	}
}
