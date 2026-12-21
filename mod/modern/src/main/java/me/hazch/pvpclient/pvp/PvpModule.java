package me.hazch.pvpclient.pvp;

import java.util.List;
import java.util.stream.Stream;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.core.module.Setting;
import me.hazch.pvpclient.pvp.movement.MovementStatusElement;

/**
 * Precise sensitivity, always sprinting and creative/spectator flight speed ({@link PvpOptions}), plus the movement
 * status on the HUD. The 1.8.9 module's input fixes, raw input and hit delay have no place on 26.3.
 */
public final class PvpModule implements ClientModule {

	/** The shared options and the movement status element's; 26.3 has none of its own. */
	private static final List<Option<?>> OPTIONS = Stream.concat(PvpOptions.ALL.stream(),
		MovementStatusElement.options().stream()).toList();

	@Override
	public String id() {
		return "pvp";
	}

	@Override
	public List<Option<?>> options() {
		return OPTIONS;
	}

	@Override
	public List<Feature> features() {
		return List.of(
			Feature.toggle("preciseSensitivity", "Sensibilidad precisa",
				"Sensibilidad exacta en porcentaje, con la velocidad vertical aparte.", FeatureCategory.PVP,
				PvpOptions.PRECISE_SENSITIVITY)
				.withSettings(
					Setting.of(PvpOptions.SENSITIVITY, "Sensibilidad", "%"),
					Setting.of(PvpOptions.VERTICAL_SENSITIVITY, "Eje vertical", "%")),
			Feature.toggle("movementModes", "Sprint automático",
				"Corres sin mantener la tecla de sprint. Mantener o alternar se elige en los controles del juego.",
				FeatureCategory.PVP, PvpOptions.MOVEMENT_MODES),
			Feature.toggle("flySpeed", "Velocidad de vuelo",
				"Vuela más rápido o más lento en creativo y en espectador.", FeatureCategory.PVP,
				PvpOptions.FLY_SPEED)
				.withSettings(Setting.of(PvpOptions.FLY_SPEED_PERCENT, "Velocidad", "%"))
				.markedAsAdvantage());
	}

	@Override
	public List<HudElement> hudElements() {
		return List.of(new MovementStatusElement());
	}

	/** Nothing to start: the mixins read the options while the game runs. */
	@Override
	public void initialize() {
	}
}
