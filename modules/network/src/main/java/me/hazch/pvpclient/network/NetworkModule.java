package me.hazch.pvpclient.network;

import java.util.List;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.core.module.FeatureKey;
import me.hazch.pvpclient.network.diag.NetOverlay;
import me.hazch.pvpclient.network.diag.NetworkControls;
import me.hazch.pvpclient.network.diag.PingElement;
import me.hazch.pvpclient.network.srv.JndiSrvLookup;
import me.hazch.pvpclient.network.srv.ServerAddressResolver;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Networking fixes and upgrades for the 1.8.9 client: SRV resolution and connection diagnostics (F8). */
public final class NetworkModule implements ClientModule {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Network");

	private static final ServerAddressResolver ADDRESS_RESOLVER = new ServerAddressResolver(new JndiSrvLookup());

	public static ServerAddressResolver addressResolver() {
		return ADDRESS_RESOLVER;
	}

	@Override
	public String id() {
		return "network";
	}

	@Override
	public List<Option<?>> options() {
		return NetworkOptions.ALL;
	}

	@Override
	public List<Feature> features() {
		return List.of(
			Feature.toggle("reducedInterpolation", "Rivales con menos retraso",
				"Ves a los rivales 1–2 ticks por detrás en vez de 3, según tu conexión.",
				FeatureCategory.NETWORK, NetworkOptions.REDUCED_INTERPOLATION).markedAsAdvantage(),
			Feature.key("diagnosticsKey", "Tecla de diagnóstico de red",
				"Muestra u oculta el panel de diagnóstico de red.",
				FeatureCategory.NETWORK, NetworkControls::keyName)
				.withKeys(new FeatureKey("toggle", "Mostrar u ocultar", NetworkControls::binding)));
	}

	@Override
	public List<HudElement> hudElements() {
		return List.of(new NetOverlay(), new PingElement());
	}

	@Override
	public void initialize() {
		NetworkControls.install();
		LOGGER.info("Network active: reducedInterpolation={}", ClientConfig.get(NetworkOptions.REDUCED_INTERPOLATION));
	}
}
