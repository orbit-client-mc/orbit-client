package me.hazch.pvpclient.scoreboard;

import java.util.List;
import java.util.stream.Stream;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** The server's sidebar: hide it, or move, scale and restyle it from the HUD editor. */
public final class ScoreboardModule implements ClientModule {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Scoreboard");
	private static final List<Option<?>> OPTIONS = Stream.concat(ScoreboardOptions.ALL.stream(),
		ScoreboardElement.options().stream()).toList();

	@Override
	public String id() {
		return "scoreboard";
	}

	@Override
	public List<Option<?>> options() {
		return OPTIONS;
	}

	@Override
	public List<Feature> features() {
		return List.of(
			Feature.toggle("hideScoreboard", "Ocultar scoreboard",
				"No dibuja el scoreboard. Para moverlo o ajustarlo, actívalo en el editor del HUD.", FeatureCategory.HUD,
				ScoreboardOptions.HIDDEN));
	}

	@Override
	public List<HudElement> hudElements() {
		return List.of(new ScoreboardElement());
	}

	@Override
	public void initialize() {
		LOGGER.info("Scoreboard module active with {} options", OPTIONS.size());
	}
}
