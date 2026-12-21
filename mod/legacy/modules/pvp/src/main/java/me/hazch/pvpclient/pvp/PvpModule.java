package me.hazch.pvpclient.pvp;

import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.core.module.FeatureKey;
import me.hazch.pvpclient.core.module.Setting;
import me.hazch.pvpclient.pvp.input.RawInput;
import me.hazch.pvpclient.pvp.movement.MovementStatusElement;
import me.hazch.pvpclient.pvp.movement.SneakMode;
import me.hazch.pvpclient.pvp.movement.SprintMode;
import me.hazch.pvpclient.pvp.movement.ToggleMovement;
import net.minecraft.client.Minecraft;
import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Vanilla bugs that hurt PvP: mouse delay (MC-67665), held-item re-equip dips and movement keys lost after
 * closing a screen (visual/input only), plus the optional hit delay removal, raw input, fresher input, precise
 * sensitivity and creative/spectator flight speed ({@link PvpOptions}).
 */
public final class PvpModule implements ClientModule {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/PvP");

	@Override
	public String id() {
		return "pvp";
	}

	@Override
	public List<Option<?>> options() {
		return LegacyPvpOptions.ALL;
	}

	@Override
	public List<Feature> features() {
		return List.of(
			Feature.toggle("removeHitDelay", "Sin retraso de golpe",
				"Quita la espera de 1.8 después de pegar al aire.", FeatureCategory.PVP,
				LegacyPvpOptions.REMOVE_HIT_DELAY),
			Feature.toggle("rawInput", "Raw input",
				"El ratón ignora la aceleración y la velocidad de puntero del sistema.", FeatureCategory.PVP,
				LegacyPvpOptions.RAW_INPUT),
			Feature.toggle("freshInput", "Menos input lag",
				"Lee el ratón y el teclado justo antes de cada tick y de mover la cámara.", FeatureCategory.PVP,
				LegacyPvpOptions.FRESH_INPUT)
				.withSettings(Setting.of(LegacyPvpOptions.FLUSH_FRAMES, "Sin frames en cola (menos FPS)")),
			Feature.toggle("preciseSensitivity", "Sensibilidad precisa",
				"Sensibilidad exacta en porcentaje, con la velocidad vertical aparte.", FeatureCategory.PVP,
				PvpOptions.PRECISE_SENSITIVITY)
				.withSettings(
					Setting.of(PvpOptions.SENSITIVITY, "Sensibilidad", "%"),
					Setting.of(PvpOptions.VERTICAL_SENSITIVITY, "Eje vertical", "%")),
			Feature.toggle("movementModes", "Sprint y agacharse",
				"Para cada tecla: mantener, alternar con una pulsación o sprint siempre.",
				FeatureCategory.PVP, PvpOptions.MOVEMENT_MODES)
				.withSettings(
					Setting.of(LegacyPvpOptions.SPRINT_MODE, "Sprint", SprintMode::label),
					Setting.of(LegacyPvpOptions.SNEAK_MODE, "Agachado", SneakMode::label))
				.withKeys(
					new FeatureKey("sprint", "Tecla de sprint", () -> Minecraft.getInstance().options.sprintKey, true),
					new FeatureKey("sneak", "Tecla de agacharse", () -> Minecraft.getInstance().options.sneakKey,
						true)),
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

	@Override
	public void initialize() {
		ToggleMovement.carryOverOldToggles();
		MinecraftClientEvents.TICK_END.register(minecraft -> RawInput.tick());
		MinecraftClientEvents.TICK_END.register(ToggleMovement::tickWorld);
		LOGGER.info("PvP fixes active: mouse-delay, reequip, key-resync, removeHitDelay={}, rawInput={}, freshInput={}",
			ClientConfig.get(LegacyPvpOptions.REMOVE_HIT_DELAY), ClientConfig.get(LegacyPvpOptions.RAW_INPUT),
			ClientConfig.get(LegacyPvpOptions.FRESH_INPUT));
	}
}
