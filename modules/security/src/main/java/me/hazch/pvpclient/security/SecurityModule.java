package me.hazch.pvpclient.security;

import me.hazch.pvpclient.core.module.ClientModule;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Hardens the vanilla client against malicious servers and content. The protections themselves are
 * always-on mixins (package {@code security.mixin}) that delegate every decision to the pure validators in
 * {@code security.guard}; this module only reports that they are active.
 */
public final class SecurityModule implements ClientModule {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Security");

	@Override
	public String id() {
		return "security";
	}

	@Override
	public void initialize() {
		LOGGER.info("Security guards active: session-log, resource-pack, particles, explosion, status-effect, item, "
			+ "synced-data, skin, text-budget, packet-sizes, server-icon, snooper-off");
	}
}
