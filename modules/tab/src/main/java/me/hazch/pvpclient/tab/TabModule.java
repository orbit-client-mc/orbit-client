package me.hazch.pvpclient.tab;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.core.module.Setting;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** The player list (held Tab): what the ping column shows and which parts are drawn. */
public final class TabModule implements ClientModule {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Tab");

	@Override
	public String id() {
		return "tab";
	}

	@Override
	public List<Option<?>> options() {
		return TabOptions.ALL;
	}

	@Override
	public List<Feature> features() {
		return List.of(
			Feature.toggle("tabList", "Tab personalizado",
				"Elige cómo se ve el ping, ocúltalo cuando es bajo y quita partes de la lista.", FeatureCategory.HUD,
				TabOptions.ENABLED)
				.withSettings(
					Setting.of(TabOptions.PING_STYLE, "Ping", style -> switch (style) {
						case BARS -> "Barras";
						case NUMBER -> "Número";
						case NONE -> "Oculto";
					}),
					Setting.of(TabOptions.HIDE_PING_BELOW, "Ocultar ping por debajo de", "ms"),
					Setting.of(TabOptions.PING_COLORS, "Color según el ping"),
					Setting.of(TabOptions.SHOW_HEADS, "Cabezas"),
					Setting.of(TabOptions.SHOW_HEADER, "Texto de arriba"),
					Setting.of(TabOptions.SHOW_FOOTER, "Texto de abajo")));
	}

	@Override
	public void initialize() {
		LOGGER.info("Tab list active with {} options", TabOptions.ALL.size());
	}
}
