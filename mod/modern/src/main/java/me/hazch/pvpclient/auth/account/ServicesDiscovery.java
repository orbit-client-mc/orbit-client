package me.hazch.pvpclient.auth.account;

import com.mojang.authlib.services.MinecraftServicesDiscoveryService;

/** The game's Minecraft services discovery, kept at start-up (see {@code AccountDiscoveryMixin}). */
public final class ServicesDiscovery {

	private static volatile MinecraftServicesDiscoveryService discovery;

	private ServicesDiscovery() {
	}

	public static void remember(MinecraftServicesDiscoveryService gameDiscovery) {
		discovery = gameDiscovery;
	}

	static MinecraftServicesDiscoveryService get() {
		MinecraftServicesDiscoveryService current = discovery;
		if (current == null) {
			throw new IllegalStateException("The game's services discovery was not captured");
		}
		return current;
	}
}
