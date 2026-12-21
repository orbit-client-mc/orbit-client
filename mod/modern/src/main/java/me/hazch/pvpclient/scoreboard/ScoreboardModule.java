package me.hazch.pvpclient.scoreboard;

import java.util.List;
import java.util.stream.Stream;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;

/** The server's sidebar: hide it, or move, scale and restyle it from the HUD editor. */
public final class ScoreboardModule implements ClientModule {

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

	/** Wraps vanilla's sidebar layer so it is left out while hidden or while our element draws it instead. */
	@Override
	public void initialize() {
		HudElementRegistry.replaceElement(VanillaHudElements.SCOREBOARD, vanilla -> (graphics, delta) -> {
			if (!ScoreboardElement.skipsVanilla(Minecraft.getInstance())) {
				vanilla.extractRenderState(graphics, delta);
			}
		});
	}
}
