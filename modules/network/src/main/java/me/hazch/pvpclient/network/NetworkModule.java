package me.hazch.pvpclient.network;

import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.network.diag.NetworkControls;
import me.hazch.pvpclient.network.srv.JndiSrvLookup;
import me.hazch.pvpclient.network.srv.ServerAddressResolver;

/** Networking fixes and upgrades for the 1.8.9 client: SRV resolution and connection diagnostics (F8). */
public final class NetworkModule implements ClientModule {

	private static final ServerAddressResolver ADDRESS_RESOLVER = new ServerAddressResolver(new JndiSrvLookup());

	public static ServerAddressResolver addressResolver() {
		return ADDRESS_RESOLVER;
	}

	@Override
	public String id() {
		return "network";
	}

	@Override
	public void initialize() {
		NetworkControls.install();
	}
}
