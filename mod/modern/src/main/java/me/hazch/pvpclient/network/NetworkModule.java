package me.hazch.pvpclient.network;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.HudElement;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import me.hazch.pvpclient.core.module.FeatureKey;
import me.hazch.pvpclient.network.diag.NetOverlay;
import me.hazch.pvpclient.network.diag.NetworkControls;
import me.hazch.pvpclient.network.diag.PingElement;

/**
 * Connection diagnostics (F8) and the ping element. The reduced interpolation of 1.8.9 is left out: 26.x moves other
 * players with its own interpolation, and the SRV fix too, since 26.x resolves SRV records itself.
 */
public final class NetworkModule implements ClientModule {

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
	}
}
